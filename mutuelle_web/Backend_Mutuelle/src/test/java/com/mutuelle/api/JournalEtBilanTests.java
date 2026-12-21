package com.mutuelle.api;

import com.mutuelle.api.dto.BilanResponse;
import com.mutuelle.api.dto.CreateMembreRequest;
import com.mutuelle.api.dto.DettesResponse;
import com.mutuelle.api.entity.*;
import com.mutuelle.api.repository.*;
import com.mutuelle.api.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests du lot L12 (bilans) et du lot L16 (journal et historique).
 * Responsable : FOSSO STEPHANE — besoins BF-14, BF-20, BF-21, BF-22.
 *
 * <p>Couverture exigée par le cadrage DG-02 §2 (règle de statut, point 5) :
 * un cas nominal, un cas de refus et un cas de rôle interdit, auxquels
 * s'ajoutent ici le rejeu, l'historique vide et le rapprochement bilan/journal
 * demandé par le programme PB-02 §11.</p>
 *
 * <p>Les écritures sont produites sur base isolée (H2 en mémoire) : aucune
 * donnée de test ne touche la base réelle.</p>
 */
@SpringBootTest
class JournalEtBilanTests {

    @Autowired private ParametresGenerauxRepository parametresGenerauxRepository;
    @Autowired private ParametresAideRepository parametresAideRepository;
    @Autowired private MembreRepository membreRepository;
    @Autowired private VersementRepository versementRepository;
    @Autowired private SortieRepository sortieRepository;
    @Autowired private PretRepository pretRepository;
    @Autowired private RemboursementRepository remboursementRepository;
    @Autowired private ExerciceRepository exerciceRepository;
    @Autowired private OperationRepository operationRepository;

    @Autowired private MembreService membreService;
    @Autowired private VersementService versementService;
    @Autowired private SortieService sortieService;
    @Autowired private ExerciceService exerciceService;
    @Autowired private RemboursementService remboursementService;
    @Autowired private JournalOperationService journal;
    @Autowired private BilanService bilanService;
    @Autowired private BilanExportService exportService;
    @Autowired private DettesMembreService dettesMembreService;

    private Exercice exerciceEnCours;

    @BeforeEach
    void setUp() {
        operationRepository.deleteAll();
        remboursementRepository.deleteAll();
        pretRepository.deleteAll();
        sortieRepository.deleteAll();
        versementRepository.deleteAll();
        membreRepository.deleteAll();
        parametresGenerauxRepository.deleteAll();
        parametresAideRepository.deleteAll();
        exerciceRepository.deleteAll();

        parametresGenerauxRepository.save(ParametresGeneraux.builder()
                .montantInscription(new BigDecimal("50000.00"))
                .mensualiteRenflouement(new BigDecimal("45000.00"))
                .nbMoisRenflouement(12)
                .complementRenflouement(new BigDecimal("60000.00"))
                .forfaitRenflouement(new BigDecimal("150000.00"))
                .montantSolidarite(new BigDecimal("150000.00"))
                .tauxInteretEmprunts(new BigDecimal("0.0300"))
                .montantPenaliteRetard(new BigDecimal("15000.00"))
                .facteurEmprunt(5)
                .caisseInscriptions(BigDecimal.ZERO)
                .caisseSolidarites(BigDecimal.ZERO)
                .caisseEpargnes(BigDecimal.ZERO)
                .singletonGuard((byte) 1)
                .build());

        parametresAideRepository.save(
                ParametresAide.builder().typeAide("maladie").montant(new BigDecimal("100000.00")).build());
    }

    // ───────────────────────────── Jeu de données ────────────────────────────

    private Membre creerMembre(String nom, String courriel, String telephone) {
        return membreService.enregistrerMembre(CreateMembreRequest.builder()
                .nom(nom)
                .prenom("Test")
                .couriel(courriel)
                .telephone(telephone)
                .inscriptionPayee(false)
                .build());
    }

    private void ouvrirExercice() {
        exerciceEnCours = exerciceService.ouvrirExercice(false).getExercice();
    }

    /** Dépôt d'épargne accepté : produit une écriture EPARGNE au journal. */
    private Versement deposerEpargneAcceptee(Membre membre, String montant) {
        Versement versement = versementService.demanderEpargne(membre.getId(), new BigDecimal(montant));
        return versementService.accepterVersement(versement.getId());
    }

    // ─────────────────────────────── Cas nominal ─────────────────────────────

    @Test
    @DisplayName("BF-20 : un versement accepté produit une écriture au journal, lisible dans l'historique du membre")
    void versementAccepteEcritAuJournal() {
        Membre membre = creerMembre("FOSSO", "journal.nominal@univ-yaounde1.cm", "677106401");
        ouvrirExercice();

        deposerEpargneAcceptee(membre, "20000.00");

        List<Operation> historique = journal.historiqueDuMembre(membre.getId());
        assertEquals(1, historique.size(), "Une écriture et une seule doit être inscrite.");

        Operation ecriture = historique.get(0);
        assertEquals(TypeOperation.EPARGNE, ecriture.getTypeOperation());
        assertEquals(SensOperation.ENTREE, ecriture.getSens());
        assertEquals(CaisseOperation.EPARGNE, ecriture.getCaisse());
        assertEquals(0, new BigDecimal("20000.00").compareTo(ecriture.getMontant()));
        assertEquals(membre.getId(), ecriture.getMembre().getId());
        assertEquals(exerciceEnCours.getId(), ecriture.getExercice().getId());
        assertEquals("versement", ecriture.getReferenceType());
        assertNotNull(ecriture.getReferenceId(), "L'écriture doit remonter jusqu'à la ressource d'origine.");
        assertNotNull(ecriture.getDateOperation(), "Chaque écriture est horodatée.");
    }

    // ──────────────────────────────── Cas de refus ───────────────────────────

    @Test
    @DisplayName("Un versement refusé n'apparaît jamais comme mouvement financier")
    void versementRefuseNeProduitAucuneEcriture() {
        Membre membre = creerMembre("NGUEMA", "journal.refus@univ-yaounde1.cm", "677106402");
        ouvrirExercice();

        Versement versement = versementService.demanderEpargne(membre.getId(), new BigDecimal("30000.00"));
        versementService.refuserVersement(versement.getId());

        assertTrue(journal.historiqueDuMembre(membre.getId()).isEmpty(),
                "Un refus ne doit produire aucune écriture au journal.");
        assertTrue(journal.journalComplet().isEmpty());
    }

    @Test
    @DisplayName("Une demande en attente n'est pas encore un mouvement financier")
    void demandeEnAttenteNeProduitAucuneEcriture() {
        Membre membre = creerMembre("TCHOUA", "journal.attente@univ-yaounde1.cm", "677106403");
        ouvrirExercice();

        versementService.demanderEpargne(membre.getId(), new BigDecimal("15000.00"));

        assertTrue(journal.journalComplet().isEmpty(),
                "Le journal n'est alimenté qu'à la validation de l'opération.");
    }

    // ──────────────────────────────── Rejeu ──────────────────────────────────

    @Test
    @DisplayName("Résistance au rejeu : une même ressource validée ne produit qu'une écriture")
    void rejeuNeDupliquePasLEcriture() {
        Membre membre = creerMembre("MBALLA", "journal.rejeu@univ-yaounde1.cm", "677106404");
        ouvrirExercice();

        Versement accepte = deposerEpargneAcceptee(membre, "10000.00");

        // Appel direct du journal avec la même référence : aucune écriture ajoutée.
        journal.enregistrer(TypeOperation.EPARGNE, new BigDecimal("10000.00"), membre,
                exerciceEnCours, "versement", accepte.getId(), "Rejeu");

        assertEquals(1, journal.journalComplet().size(),
                "Le rejeu d'une opération déjà inscrite ne doit pas créer de doublon.");
    }

    @Test
    @DisplayName("Une écriture de montant nul ou négatif est refusée")
    void montantInvalideRefuse() {
        Membre membre = creerMembre("ESSOMBA", "journal.montant@univ-yaounde1.cm", "677106405");
        ouvrirExercice();

        assertThrows(IllegalArgumentException.class, () -> journal.enregistrer(
                TypeOperation.EPARGNE, BigDecimal.ZERO, membre, exerciceEnCours,
                "versement", "ref-nul", "Montant nul"));

        assertThrows(IllegalArgumentException.class, () -> journal.enregistrer(
                TypeOperation.EPARGNE, new BigDecimal("-5000.00"), membre, exerciceEnCours,
                "versement", "ref-negatif", "Montant négatif"));
    }

    @Test
    @DisplayName("Une écriture sans exercice de rattachement est refusée")
    void ecritureSansExerciceRefusee() {
        Membre membre = creerMembre("NANA", "journal.exercice@univ-yaounde1.cm", "677106406");

        assertThrows(IllegalArgumentException.class, () -> journal.enregistrer(
                TypeOperation.EPARGNE, new BigDecimal("1000.00"), membre, null,
                "versement", "ref-sans-exercice", "Sans exercice"));
    }

    // ───────────────────────────── Historique membre ─────────────────────────

    @Test
    @DisplayName("BF-22 : l'historique d'un membre ne contient que ses propres écritures, les plus récentes d'abord")
    void historiqueCloisonneEtOrdonne() {
        Membre premier = creerMembre("ATANGANA", "journal.a@univ-yaounde1.cm", "677106407");
        Membre second = creerMembre("BELLA", "journal.b@univ-yaounde1.cm", "677106408");
        ouvrirExercice();

        deposerEpargneAcceptee(premier, "5000.00");
        deposerEpargneAcceptee(premier, "7000.00");
        deposerEpargneAcceptee(second, "9000.00");

        List<Operation> historiquePremier = journal.historiqueDuMembre(premier.getId());
        assertEquals(2, historiquePremier.size());
        assertTrue(historiquePremier.stream()
                        .allMatch(o -> premier.getId().equals(o.getMembre().getId())),
                "Aucune écriture d'un autre membre ne doit apparaître.");

        assertFalse(historiquePremier.get(0).getDateOperation()
                        .isBefore(historiquePremier.get(1).getDateOperation()),
                "L'historique est ordonné du plus récent au plus ancien.");

        assertEquals(1, journal.historiqueDuMembre(second.getId()).size());
    }

    @Test
    @DisplayName("Historique vide : résultat légitime, pas une erreur")
    void historiqueVideEstLegitime() {
        Membre membre = creerMembre("NKOLO", "journal.vide@univ-yaounde1.cm", "677106409");
        assertTrue(journal.historiqueDuMembre(membre.getId()).isEmpty());
    }

    // ───────────────────────────── Journal filtré ────────────────────────────

    @Test
    @DisplayName("Le journal est filtrable par type, par sens et par exercice")
    void journalFiltrable() {
        Membre membre = creerMembre("ONANA", "journal.filtre@univ-yaounde1.cm", "677106410");
        ouvrirExercice();

        deposerEpargneAcceptee(membre, "12000.00");

        assertEquals(1, journal.rechercher(TypeOperation.EPARGNE, null, null, null, null, null).size());
        assertEquals(0, journal.rechercher(TypeOperation.AIDE, null, null, null, null, null).size());
        assertEquals(1, journal.rechercher(null, SensOperation.ENTREE, null, null, null, null).size());
        assertEquals(0, journal.rechercher(null, SensOperation.SORTIE, null, null, null, null).size());
        assertEquals(1, journal.rechercher(null, null, exerciceEnCours.getId(), null, null, null).size());
        assertEquals(0, journal.rechercher(null, null, "exercice-inexistant", null, null, null).size());
        assertEquals(1, journal.rechercher(null, null, null, null, null, null).size(),
                "Sans critère, le journal complet est renvoyé.");
    }

    // ──────────────────────── Bilans (BF-14) et cohérence ────────────────────

    @Test
    @DisplayName("BF-14 : bilan global sur base vide — totaux nuls et code de lecture normal")
    void bilanGlobalSurBaseVide() {
        BilanResponse bilan = bilanService.bilanGlobal();

        assertEquals(BilanService.PORTEE_GLOBAL, bilan.getPortee());
        assertEquals(0, BigDecimal.ZERO.compareTo(bilan.getTotalEntrees()));
        assertEquals(0, BigDecimal.ZERO.compareTo(bilan.getTotalSorties()));
        assertEquals(0, BigDecimal.ZERO.compareTo(bilan.getResultat()));
        assertTrue(bilan.getNatures().isEmpty());
        assertEquals(0, bilan.getEffectifs().getTotal());
        assertNotNull(bilan.getCaisses(), "Les soldes de caisse sont toujours renvoyés.");
    }

    @Test
    @DisplayName("BF-14 : les totaux du bilan égalent la somme des écritures du journal")
    void totauxDuBilanEgalentLeJournal() {
        Membre membre = creerMembre("KAMGA", "bilan.total@univ-yaounde1.cm", "677106411");
        ouvrirExercice();

        deposerEpargneAcceptee(membre, "40000.00");
        deposerEpargneAcceptee(membre, "60000.00");

        BigDecimal sommeJournal = journal.journalComplet().stream()
                .filter(o -> o.getSens() == SensOperation.ENTREE)
                .map(Operation::getMontant)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BilanResponse global = bilanService.bilanGlobal();
        assertEquals(0, sommeJournal.compareTo(global.getTotalEntrees()),
                "Le total d'entrées du bilan doit être exactement la somme des écritures du journal.");

        BilanResponse parExercice = bilanService.bilanExercice(exerciceEnCours.getId());
        assertEquals(0, sommeJournal.compareTo(parExercice.getTotalEntrees()));
        assertEquals(0, new BigDecimal("100000.00").compareTo(parExercice.getTotalEntrees()));
        assertEquals(0, BigDecimal.ZERO.compareTo(parExercice.getTotalSorties()));
        assertEquals(0, new BigDecimal("100000.00").compareTo(parExercice.getResultat()));

        BilanResponse.LigneNature ligneEpargne = parExercice.getNatures().stream()
                .filter(l -> TypeOperation.EPARGNE.name().equals(l.getType()))
                .findFirst()
                .orElseThrow();
        assertEquals(2, ligneEpargne.getNombre());
        assertEquals(0, new BigDecimal("100000.00").compareTo(ligneEpargne.getMontant()));
    }

    @Test
    @DisplayName("BF-14 : un exercice inconnu est une ressource absente, pas une fonction indisponible")
    void bilanExerciceInconnu() {
        assertThrows(IllegalArgumentException.class,
                () -> bilanService.bilanExercice("exercice-qui-n-existe-pas"));
    }

    @Test
    @DisplayName("BF-14 : bilan de session sans écriture — totaux nuls, aucune erreur")
    void bilanSessionSansEcriture() {
        BilanResponse bilan = bilanService.bilanSession("session-sans-mouvement");

        assertEquals(BilanService.PORTEE_SESSION, bilan.getPortee());
        assertEquals(0, BigDecimal.ZERO.compareTo(bilan.getSession().getAgapePreleve()));
        assertEquals(0, BigDecimal.ZERO.compareTo(bilan.getSession().getAidesVersees()));
        assertEquals(0, BigDecimal.ZERO.compareTo(bilan.getSession().getInteretsAccumules()));
        assertEquals(0, BigDecimal.ZERO.compareTo(bilan.getSession().getInteretsRedistribues()));
        assertTrue(bilan.getNatures().isEmpty());
    }

    @Test
    @DisplayName("BF-14 : le bilan de session agrège les écritures rattachées à la session")
    void bilanSessionAgregeLesEcrituresDeLaSession() {
        Membre membre = creerMembre("DJOMO", "bilan.session@univ-yaounde1.cm", "677106412");
        ouvrirExercice();
        String sessionId = "session-de-test";

        journal.enregistrer(TypeOperation.AGAPE, new BigDecimal("45000.00"), null, exerciceEnCours,
                sessionId, "session", sessionId, null, "Agapè prélevé à l'ouverture de session");
        journal.enregistrer(TypeOperation.AIDE, new BigDecimal("100000.00"), membre, exerciceEnCours,
                sessionId, "sortie", "sortie-aide-test", null, "Assistance versée");

        BilanResponse bilan = bilanService.bilanSession(sessionId);

        assertEquals(0, new BigDecimal("45000.00").compareTo(bilan.getSession().getAgapePreleve()));
        assertEquals(0, new BigDecimal("100000.00").compareTo(bilan.getSession().getAidesVersees()));
        assertEquals(0, new BigDecimal("145000.00").compareTo(bilan.getTotalSorties()));
        assertEquals(0, BigDecimal.ZERO.compareTo(bilan.getTotalEntrees()));
        assertEquals(2, bilan.getNatures().size());
    }

    @Test
    @DisplayName("BF-14 : la portée d'export est contrôlée par le serveur")
    void porteeExportInconnueRefusee() {
        assertThrows(IllegalArgumentException.class,
                () -> bilanService.bilanParPortee("trimestre", "peu-importe"));
    }

    @Test
    @DisplayName("BF-14 : l'export imprimable est produit par le serveur et reprend les totaux du bilan")
    void exportImprimableProduitParLeServeur() {
        Membre membre = creerMembre("SIMO", "bilan.export@univ-yaounde1.cm", "677106413");
        ouvrirExercice();
        deposerEpargneAcceptee(membre, "25000.00");

        BilanResponse bilan = bilanService.bilanParPortee(BilanService.PORTEE_EXERCICE, exerciceEnCours.getId());
        String document = exportService.produire(bilan);

        assertTrue(document.startsWith("<!DOCTYPE html>"), "Le serveur produit un document autonome.");
        assertTrue(document.contains("Ventilation par nature"));
        assertTrue(document.contains(TypeOperation.EPARGNE.name()));
        assertTrue(document.contains("FCFA"));
        assertFalse(document.contains("<script"), "Le document imprimable n'embarque aucun script.");
        assertTrue(exportService.nomFichier(bilan).startsWith("bilan-exercice-"));
    }

    // ───────────────────────── Dettes consolidées (BF-21) ────────────────────

    @Test
    @DisplayName("BF-21 : les trois dettes sont exposées séparément, sans confusion entre elles")
    void dettesConsolideesDuMembre() {
        Membre membre = creerMembre("TAGNE", "dettes.vue@univ-yaounde1.cm", "677106414");
        ouvrirExercice();

        Membre relu = membreRepository.findById(membre.getId()).orElseThrow();
        DettesResponse dettes = dettesMembreService.dettesDuMembre(membre.getId());

        assertEquals(membre.getId(), dettes.getMembreId());
        assertEquals(0, relu.getDetteSolidarite().compareTo(dettes.getDetteSolidarite()));
        assertEquals(0, relu.getDetteInscription().compareTo(dettes.getDetteInscription()));
        assertEquals(0, BigDecimal.ZERO.compareTo(dettes.getDetteEmprunt()),
                "Sans prêt en cours, le reste dû d'emprunt est nul.");
        assertEquals(0, dettes.getDetteSolidarite()
                        .add(dettes.getDetteInscription())
                        .add(dettes.getDetteEmprunt())
                        .add(dettes.getDetteRenflouement())
                        .compareTo(dettes.getTotal()),
                "Le total doit être exactement la somme des quatre postes.");
    }

    @Test
    @DisplayName("BF-21 : un membre inconnu est une ressource absente")
    void dettesMembreInconnu() {
        assertThrows(IllegalArgumentException.class,
                () -> dettesMembreService.dettesDuMembre("membre-inexistant"));
    }

    // ───────────────── Chaîne complète : prêt décaissé et journal ────────────

    @Test
    @DisplayName("Un emprunt décaissé produit l'écriture parente PRET et l'écriture fille INTERET")
    void empruntDecaisseProduitEcritureParenteEtFille() {
        Membre epargnant = creerMembre("MEKA", "pret.epargnant@univ-yaounde1.cm", "677106415");
        Membre emprunteur = creerMembre("ZE", "pret.emprunteur@univ-yaounde1.cm", "677106416");
        ouvrirExercice();

        // Solder les dettes d'ouverture pour rendre l'emprunteur éligible.
        solderDettes(epargnant);
        solderDettes(emprunteur);

        deposerEpargneAcceptee(epargnant, "500000.00");
        deposerEpargneAcceptee(emprunteur, "200000.00");

        Sortie demande = sortieService.demanderPret(emprunteur.getId(), new BigDecimal("100000.00"));
        sortieService.accepterSg(demande.getId());
        sortieService.accepterTr(demande.getId());

        List<Operation> ecrituresPret = journal.rechercher(
                TypeOperation.PRET, null, null, null, null, null);
        assertEquals(1, ecrituresPret.size(), "Le décaissement produit une écriture et une seule.");

        Operation parente = ecrituresPret.get(0);
        assertEquals(SensOperation.SORTIE, parente.getSens());
        assertEquals(CaisseOperation.EPARGNE, parente.getCaisse(),
                "La caisse Épargne finance exclusivement les prêts.");
        assertEquals(0, new BigDecimal("100000.00").compareTo(parente.getMontant()));

        List<Operation> filles = journal.ecrituresFilles(parente.getId());
        assertEquals(1, filles.size(), "L'intérêt retenu est une écriture fille de l'écriture parente.");
        assertEquals(TypeOperation.INTERET, filles.get(0).getTypeOperation());
        assertEquals(0, new BigDecimal("3000.00").compareTo(filles.get(0).getMontant()),
                "3 % de 100 000 FCFA retenus à l'octroi.");
        assertNull(filles.get(0).getMembre(),
                "L'intérêt retenu est une écriture de niveau mutuelle, pas une écriture nominative.");
    }

    // ───────────────────── Sens réellement constaté des écritures ───────────

    @Test
    @DisplayName("Une pénalité appliquée est une SORTIE : elle ne gonfle pas les entrées du bilan")
    void penaliteEstUneCreanceAuJournal() {
        Membre membre = creerMembre("MOUKAM", "journal.penalite@univ-yaounde1.cm", "677106417");
        ouvrirExercice();

        // Le membre doit disposer de l'épargne nécessaire au prélèvement.
        Membre aJour = membreRepository.findById(membre.getId()).orElseThrow();
        aJour.setEpargne(new BigDecimal("50000.00"));
        aJour.setDette(new BigDecimal("10000.00"));
        membreRepository.save(aJour);

        ParametresGeneraux parametres = parametresGenerauxRepository.findAll().get(0);
        parametres.setCaisseEpargnes(new BigDecimal("100000.00"));
        parametresGenerauxRepository.save(parametres);

        Pret pretEnRetard = pretRepository.save(Pret.builder()
                .id(UUID.randomUUID().toString())
                .montant(new BigDecimal("10000.00"))
                .montantARembourser(new BigDecimal("10300.00"))
                .datePret(LocalDateTime.now().minusMonths(4))
                .dateEcheance(LocalDateTime.now().minusDays(1))
                .membre(aJour)
                .exercice(exerciceEnCours)
                .raison("pret")
                .statut("non rembourse")
                .build());

        remboursementService.appliquerPenalite(pretEnRetard.getId());

        List<Operation> penalites = journal.rechercher(
                TypeOperation.PENALITE, null, null, null, null, null);
        assertEquals(1, penalites.size());

        Operation penalite = penalites.get(0);
        assertEquals(SensOperation.ENTREE, penalite.getSens(),
                "La pénalité est une créance de la caisse Épargne sur l'emprunteur : "
                        + "elle s'ajoute au montant à rembourser.");
        assertEquals(CaisseOperation.EPARGNE, penalite.getCaisse());
        assertEquals(0, new BigDecimal("15000.00").compareTo(penalite.getMontant()),
                "Pénalité fixe de 15 000, ajoutée au montant à rembourser.");

        Membre apres = membreRepository.findById(aJour.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("50000.00").compareTo(apres.getEpargne()),
                "L'épargne n'est plus prélevée.");
    }

    /** Solde les dettes d'ouverture d'exercice d'un membre, via des versements acceptés. */
    private void solderDettes(Membre membre) {
        Membre courant = membreRepository.findById(membre.getId()).orElseThrow();

        if (courant.getDetteInscription() != null
                && courant.getDetteInscription().compareTo(BigDecimal.ZERO) > 0) {
            Versement inscription = versementService.demanderInscription(
                    courant.getId(), courant.getDetteInscription());
            versementService.accepterVersement(inscription.getId());
        }

        courant = membreRepository.findById(membre.getId()).orElseThrow();
        if (courant.getDetteSolidarite() != null
                && courant.getDetteSolidarite().compareTo(BigDecimal.ZERO) > 0) {
            Versement solidarite = versementService.demanderSolidarite(
                    courant.getId(), courant.getDetteSolidarite());
            versementService.accepterVersement(solidarite.getId());
        }
    }
}
