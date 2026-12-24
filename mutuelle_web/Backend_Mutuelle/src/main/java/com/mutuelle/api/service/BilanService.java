package com.mutuelle.api.service;

import com.mutuelle.api.dto.BilanResponse;
import com.mutuelle.api.entity.*;
import com.mutuelle.api.repository.ExerciceRepository;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.OperationRepository;
import com.mutuelle.api.repository.PretRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Bilans global, par exercice et par session — lot L12 (besoin BF-14).
 *
 * <p>Tous les totaux sont calculés ici, à partir du journal des opérations et
 * des soldes persistés : aucun total n'est recomposé par le client
 * (Contrat API API-02 §6.9, règle d'architecture DG-02 §5.5).</p>
 *
 * <p>Si la base ne contient aucune opération, le bilan est renvoyé avec des
 * totaux nuls et un code 200 : un journal vide est un résultat légitime, pas
 * une erreur.</p>
 */
@Service
@Slf4j
public class BilanService {

    /** Portées reconnues par le contrat. */
    public static final String PORTEE_GLOBAL = "global";
    public static final String PORTEE_EXERCICE = "exercice";
    public static final String PORTEE_SESSION = "session";

    private static final DateTimeFormatter FORMAT_LIBELLE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private MembreRepository membreRepository;

    @Autowired
    private PretRepository pretRepository;

    @Autowired
    private ExerciceRepository exerciceRepository;

    @Autowired
    private ParametresGenerauxService parametresGenerauxService;

    @Autowired
    private SimulationClock horloge;

    // ─────────────────────────────── Portée globale ───────────────────────────

    /**
     * Bilan global : caisses, trésor, dettes, prêts en cours, effectifs,
     * et ventilation de la totalité du journal.
     */
    @Transactional(readOnly = true)
    public BilanResponse bilanGlobal() {
        List<BilanResponse.LigneNature> natures = versLignes(operationRepository.ventilationGlobale());
        BigDecimal entrees = valeur(operationRepository.totalParSens(SensOperation.ENTREE));
        BigDecimal sorties = valeur(operationRepository.totalParSens(SensOperation.SORTIE));

        ParametresGeneraux parametres = parametresGenerauxService.getParametres();
        BigDecimal caisseInscription = valeur(parametres.getCaisseInscriptions());
        BigDecimal caisseSolidarite = valeur(parametres.getCaisseSolidarites());
        BigDecimal caisseEpargne = valeur(parametres.getCaisseEpargnes());

        List<Membre> membres = membreRepository.findAll();
        BigDecimal totalEpargnes = BigDecimal.ZERO;
        BigDecimal totalInterets = BigDecimal.ZERO;
        BigDecimal detteInscription = BigDecimal.ZERO;
        BigDecimal detteSolidarite = BigDecimal.ZERO;
        BigDecimal detteRenflouement = BigDecimal.ZERO;
        BigDecimal detteEmprunt = BigDecimal.ZERO;
        long actifs = 0;
        for (Membre membre : membres) {
            totalEpargnes = totalEpargnes.add(valeur(membre.getEpargne()));
            totalInterets = totalInterets.add(valeur(membre.getInteret()));
            detteInscription = detteInscription.add(valeur(membre.getDetteInscription()));
            detteSolidarite = detteSolidarite.add(valeur(membre.getDetteSolidarite()));
            detteRenflouement = detteRenflouement.add(valeur(membre.getDetteRenflouement()));
            detteEmprunt = detteEmprunt.add(valeur(membre.getDette()));
            if (!"Inactif".equals(membre.getEtat())) {
                actifs++;
            }
        }

        List<Pret> pretsEnCours = pretRepository.findAll().stream()
                .filter(p -> "non rembourse".equals(p.getStatut()))
                .toList();
        BigDecimal montantPrets = BigDecimal.ZERO;
        BigDecimal resteDuPrets = BigDecimal.ZERO;
        for (Pret pret : pretsEnCours) {
            montantPrets = montantPrets.add(valeur(pret.getMontant()));
            resteDuPrets = resteDuPrets.add(valeur(pret.getMontantARembourser()));
        }

        return BilanResponse.builder()
                .portee(PORTEE_GLOBAL)
                .porteeId(null)
                .porteeLibelle("Bilan global de la mutuelle")
                .periode(periode(operationRepository.periodeGlobale()))
                .natures(natures)
                .totalEntrees(entrees)
                .totalSorties(sorties)
                .resultat(entrees.subtract(sorties))
                .caisses(BilanResponse.Caisses.builder()
                        .inscription(caisseInscription)
                        .solidarite(caisseSolidarite)
                        .epargne(caisseEpargne)
                        .total(caisseInscription.add(caisseSolidarite).add(caisseEpargne))
                        .build())
                .tresor(BilanResponse.Tresor.builder()
                        .totalEpargnes(totalEpargnes)
                        .totalInterets(totalInterets)
                        .build())
                .dettes(BilanResponse.Dettes.builder()
                        .detteInscription(detteInscription)
                        .detteSolidarite(detteSolidarite)
                        .detteRenflouement(detteRenflouement)
                        .detteEmprunt(detteEmprunt)
                        .total(detteInscription.add(detteSolidarite).add(detteRenflouement).add(detteEmprunt))
                        .build())
                .effectifs(BilanResponse.Effectifs.builder()
                        .total(membres.size())
                        .actifs(actifs)
                        .inactifs(membres.size() - actifs)
                        .build())
                .pretsEnCours(BilanResponse.PretsEnCours.builder()
                        .nombre(pretsEnCours.size())
                        .montantTotal(montantPrets)
                        .resteDu(resteDuPrets)
                        .build())
                .calculeLe(horloge.now())
                .build();
    }

    // ────────────────────────────── Portée exercice ──────────────────────────

    /**
     * Bilan d'un exercice : entrées, sorties, renflouement et résultat.
     *
     * @throws IllegalArgumentException si l'exercice est inconnu (404 côté API)
     */
    @Transactional(readOnly = true)
    public BilanResponse bilanExercice(String exerciceId) {
        Exercice exercice = exerciceRepository.findById(exerciceId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Aucun exercice ne porte l'identifiant " + exerciceId + "."));

        List<BilanResponse.LigneNature> natures =
                versLignes(operationRepository.ventilationParExercice(exerciceId));
        BigDecimal entrees = valeur(
                operationRepository.totalParSensEtExercice(SensOperation.ENTREE, exerciceId));
        BigDecimal sorties = valeur(
                operationRepository.totalParSensEtExercice(SensOperation.SORTIE, exerciceId));

        // Dettes restantes des membres au moment de la lecture : le report de
        // fin d'exercice relève du lot L6, aucune valeur n'est anticipée ici.
        BigDecimal detteInscription = BigDecimal.ZERO;
        BigDecimal detteSolidarite = BigDecimal.ZERO;
        BigDecimal detteRenflouement = BigDecimal.ZERO;
        BigDecimal detteEmprunt = BigDecimal.ZERO;
        for (Membre membre : membreRepository.findAll()) {
            detteInscription = detteInscription.add(valeur(membre.getDetteInscription()));
            detteSolidarite = detteSolidarite.add(valeur(membre.getDetteSolidarite()));
            detteRenflouement = detteRenflouement.add(valeur(membre.getDetteRenflouement()));
            detteEmprunt = detteEmprunt.add(valeur(membre.getDette()));
        }

        BilanResponse.Periode periode = periode(operationRepository.periodeExercice(exerciceId));
        if (periode.getDebut() == null) {
            // Journal vide pour cet exercice : on retient les bornes réelles de
            // l'exercice plutôt que de laisser la période indéterminée.
            periode.setDebut(exercice.getDateOuverture());
            periode.setFin(exercice.getDateFermeture());
        }

        return BilanResponse.builder()
                .portee(PORTEE_EXERCICE)
                .porteeId(exerciceId)
                .porteeLibelle(libelleExercice(exercice))
                .periode(periode)
                .natures(natures)
                .totalEntrees(entrees)
                .totalSorties(sorties)
                .resultat(entrees.subtract(sorties))
                .dettes(BilanResponse.Dettes.builder()
                        .detteInscription(detteInscription)
                        .detteSolidarite(detteSolidarite)
                        .detteRenflouement(detteRenflouement)
                        .detteEmprunt(detteEmprunt)
                        .total(detteInscription.add(detteSolidarite).add(detteRenflouement).add(detteEmprunt))
                        .build())
                .calculeLe(horloge.now())
                .build();
    }

    // ─────────────────────────────── Portée session ──────────────────────────

    /**
     * Bilan d'une session : agapè prélevé, aides versées, intérêts accumulés
     * et redistribués.
     *
     * <p>Le calcul s'appuie uniquement sur les écritures du journal portant
     * cette session. La table des sessions est livrée par le lot L5 : tant
     * qu'aucune écriture n'y est rattachée, le bilan renvoie des totaux nuls
     * avec un code 200, ce qui est le résultat exact pour une session sans
     * mouvement.</p>
     */
    @Transactional(readOnly = true)
    public BilanResponse bilanSession(String sessionId) {
        List<BilanResponse.LigneNature> natures =
                versLignes(operationRepository.ventilationParSession(sessionId));
        BigDecimal entrees = valeur(
                operationRepository.totalParSensEtSession(SensOperation.ENTREE, sessionId));
        BigDecimal sorties = valeur(
                operationRepository.totalParSensEtSession(SensOperation.SORTIE, sessionId));

        BigDecimal agape = valeur(
                operationRepository.totalParTypeEtSession(TypeOperation.AGAPE, sessionId));
        BigDecimal aides = valeur(
                operationRepository.totalParTypeEtSession(TypeOperation.AIDE, sessionId));
        BigDecimal interetsAccumules = valeur(
                operationRepository.totalParTypeEtSession(TypeOperation.INTERET, sessionId))
                .add(valeur(operationRepository.totalParTypeEtSession(TypeOperation.PENALITE, sessionId)));

        // Les intérêts redistribués sont les écritures INTERET de sens SORTIE
        // produites à la clôture de session (lot L7). Tant que la clôture n'est
        // pas livrée, le montant reste nul : il n'est jamais estimé.
        BigDecimal interetsRedistribues = natures.stream()
                .filter(l -> TypeOperation.INTERET.name().equals(l.getType())
                        && SensOperation.SORTIE.name().equals(l.getSens()))
                .map(BilanResponse.LigneNature::getMontant)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return BilanResponse.builder()
                .portee(PORTEE_SESSION)
                .porteeId(sessionId)
                .porteeLibelle("Bilan de la session " + sessionId)
                .periode(periode(operationRepository.periodeSession(sessionId)))
                .natures(natures)
                .totalEntrees(entrees)
                .totalSorties(sorties)
                .resultat(entrees.subtract(sorties))
                .session(BilanResponse.Session.builder()
                        .agapePreleve(agape)
                        .aidesVersees(aides)
                        .interetsAccumules(interetsAccumules)
                        .interetsRedistribues(interetsRedistribues)
                        .build())
                .calculeLe(horloge.now())
                .build();
    }

    /** Aiguillage utilisé par la route d'export {@code /api/bilan/{portee}/{id}/export}. */
    @Transactional(readOnly = true)
    public BilanResponse bilanParPortee(String portee, String id) {
        if (portee == null) {
            throw new IllegalArgumentException("La portée du bilan est obligatoire.");
        }
        return switch (portee.toLowerCase()) {
            case PORTEE_GLOBAL -> bilanGlobal();
            case PORTEE_EXERCICE -> bilanExercice(id);
            case PORTEE_SESSION -> bilanSession(id);
            default -> throw new IllegalArgumentException(
                    "Portée de bilan inconnue : " + portee + ". Valeurs acceptées : global, exercice, session.");
        };
    }

    // ───────────────────────────────── Outils ────────────────────────────────

    private static BigDecimal valeur(BigDecimal montant) {
        return montant != null ? montant : BigDecimal.ZERO;
    }

    private static List<BilanResponse.LigneNature> versLignes(List<Object[]> agregats) {
        List<BilanResponse.LigneNature> lignes = new ArrayList<>();
        if (agregats == null) {
            return lignes;
        }
        for (Object[] ligne : agregats) {
            TypeOperation type = (TypeOperation) ligne[0];
            SensOperation sens = (SensOperation) ligne[1];
            lignes.add(BilanResponse.LigneNature.builder()
                    .type(type != null ? type.name() : null)
                    .sens(sens != null ? sens.name() : null)
                    .montant(valeur((BigDecimal) ligne[2]))
                    .nombre(ligne[3] != null ? ((Number) ligne[3]).longValue() : 0L)
                    .build());
        }
        return lignes;
    }

    private static BilanResponse.Periode periode(List<Object[]> bornes) {
        LocalDateTime debut = null;
        LocalDateTime fin = null;
        if (bornes != null && !bornes.isEmpty() && bornes.get(0) != null) {
            Object[] ligne = bornes.get(0);
            debut = (LocalDateTime) ligne[0];
            fin = (LocalDateTime) ligne[1];
        }
        return BilanResponse.Periode.builder().debut(debut).fin(fin).build();
    }

    /**
     * Libellé d'exercice dérivé des dates réellement enregistrées : la table
     * {@code exercices} ne porte pas de champ nom, aucun libellé n'est inventé.
     */
    private static String libelleExercice(Exercice exercice) {
        if (exercice.getDateOuverture() == null) {
            return "Exercice " + exercice.getId();
        }
        String debut = exercice.getDateOuverture().format(FORMAT_LIBELLE);
        return exercice.getDateFermeture() != null
                ? "Exercice du " + debut + " au " + exercice.getDateFermeture().format(FORMAT_LIBELLE)
                : "Exercice ouvert le " + debut + " (en cours)";
    }
}
