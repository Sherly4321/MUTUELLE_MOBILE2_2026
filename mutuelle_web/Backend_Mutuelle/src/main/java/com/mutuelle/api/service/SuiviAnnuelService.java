package com.mutuelle.api.service;

import com.mutuelle.api.entity.*;
import com.mutuelle.api.repository.ExerciceRepository;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.OperationRepository;
import com.mutuelle.api.repository.RenflouementRepository;
import com.mutuelle.api.repository.VersementRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Suivi annuel individuel de la solidarité et du renflouement (Bilan réunion §3.3).
 *
 * <p>Pour l'exercice X et l'exercice précédent X-1, par membre et par poste :</p>
 * <ul>
 *   <li>État à X-1 : montant versé pendant l'exercice X-1 ;</li>
 *   <li>Dette à X-1 : reste dû à la fin de l'exercice X-1 (dû cumulé − versé cumulé) ;</li>
 *   <li>Versé à X : montant versé pendant l'exercice X ;</li>
 *   <li>Dette à X : reste dû (dette enregistrée pour l'exercice en cours).</li>
 * </ul>
 * <p>La formule dictée en réunion, (État X-1 + Versé X) − Dette X-1, est fournie à part
 * (« formuleReunion ») : son sens reste à valider avec l'enseignante.</p>
 */
@Service
public class SuiviAnnuelService {

    @Autowired private ExerciceRepository exerciceRepository;
    @Autowired private MembreRepository membreRepository;
    @Autowired private VersementRepository versementRepository;
    @Autowired private RenflouementRepository renflouementRepository;
    @Autowired private OperationRepository operationRepository;
    @Autowired private ParametresGenerauxService parametresService;

    public record Poste(BigDecimal etatPrecedent, BigDecimal dettePrecedente, BigDecimal verse, BigDecimal dette,
                        BigDecimal formuleReunion) {
    }

    public record Ligne(String membreId, String nom, String prenom, String etat, Poste solidarite, Poste renflouement) {
    }

    public record Suivi(String exerciceId, LocalDateTime dateOuverture, String exercicePrecedentId,
                        LocalDateTime dateOuverturePrecedent, boolean enCours, List<Ligne> lignes) {
    }

    /** Ligne du bilan des membres (photo bilan.jpg, explication de la SG). */
    public record LigneBilan(String membreId, String nom, String prenom, String etat, boolean nouveau,
                             BigDecimal etatDebut, BigDecimal dette, BigDecimal versement, BigDecimal detteSolidarite,
                             BigDecimal detteFinPrecedente, BigDecimal etatRenflouement, BigDecimal resteRenflouement,
                             BigDecimal detteTotale) {
    }

    public record BilanMembres(String exerciceId, int annee, LocalDateTime dateOuverture, boolean enCours,
                               BigDecimal forfaitSolidarite, BigDecimal partRenflouement, boolean premierExercice, List<LigneBilan> lignes) {
    }

    /** Dettes d'un membre à l'ouverture de l'exercice, puis paiements et part de renflouement de l'exercice. */
    public record Mouvements(BigDecimal solidariteOuverture, BigDecimal renflouementOuverture, BigDecimal inscriptionOuverture,
                             BigDecimal payeSolidarite, BigDecimal payeRenflouement, BigDecimal payeInscription,
                             BigDecimal partRenflouement) {
    }

    /**
     * Calcul d'une ligne du bilan des membres, à partir des dettes réellement enregistrées.
     * <ul>
     *   <li>Dette = dette de solidarité à l'ouverture, dans la limite du forfait ; État début = forfait − Dette ;</li>
     *   <li>Dette Solidarité = Dette − Versement ;</li>
     *   <li>Dette fin N-1 = arriérés de renflouement et d'inscription, et solidarité due au-delà du forfait
     *       (anciens soldes, où solidarité et renflouement étaient confondus) ;</li>
     *   <li>Reste renflouement = Dette fin N-1 + part de renflouement − État Renflouement ; pour un nouveau
     *       membre, l'inscription encore due s'y ajoute (elle n'est pas un arriéré) ;</li>
     *   <li>Dette Totale = Dette Solidarité + Reste renflouement.</li>
     * </ul>
     */
    public static LigneBilan ligneBilan(String membreId, String nom, String prenom, String etat, boolean nouveau,
                                        BigDecimal forfaitSolidarite, Mouvements mv) {
        BigDecimal forfait = valeur(forfaitSolidarite);
        BigDecimal dette = positif(mv.solidariteOuverture()).min(forfait);
        BigDecimal auDela = positif(mv.solidariteOuverture()).subtract(dette);
        // Un versement de solidarité supérieur à la Dette règle ensuite les anciens arriérés.
        BigDecimal versement = mv.payeSolidarite().min(dette);
        BigDecimal surplus = mv.payeSolidarite().subtract(versement);
        BigDecimal detteSol = dette.subtract(versement);
        BigDecimal inscription = positif(mv.inscriptionOuverture());
        BigDecimal finPrec = auDela.add(positif(mv.renflouementOuverture())).add(nouveau ? BigDecimal.ZERO : inscription);
        BigDecimal etatRenf = mv.payeRenflouement().add(mv.payeInscription()).add(surplus);
        BigDecimal reste = positif(finPrec.add(nouveau ? inscription : BigDecimal.ZERO)
                .add(mv.partRenflouement()).subtract(etatRenf));
        return new LigneBilan(membreId, nom, prenom, etat, nouveau, forfait.subtract(dette), dette, versement, detteSol,
                finPrec, etatRenf, reste, detteSol.add(reste));
    }

    /** Bilan des membres d'un exercice (par défaut : l'exercice en cours, sinon le dernier). */
    @Transactional(readOnly = true)
    public BilanMembres bilanMembres(String exerciceId) {
        List<Exercice> exercices = new ArrayList<>(exerciceRepository.findAllByOrderByDateOuvertureDesc());
        if (exercices.isEmpty()) {
            throw new IllegalArgumentException("Aucun exercice : le bilan des membres n'est pas disponible.");
        }
        Collections.reverse(exercices);
        int ix = exercices.size() - 1;
        for (int i = 0; i < exercices.size(); i++) {
            Exercice e = exercices.get(i);
            if (exerciceId != null && !exerciceId.isBlank() ? e.getId().equals(exerciceId) : "en cours".equals(e.getStatut())) {
                ix = i;
            }
        }
        if (exerciceId != null && !exerciceId.isBlank() && !exercices.get(ix).getId().equals(exerciceId)) {
            throw new IllegalArgumentException("Cet exercice n'existe pas.");
        }
        Exercice x = exercices.get(ix);
        Map<String, Integer> rang = new HashMap<>();
        for (int i = 0; i < exercices.size(); i++) {
            rang.put(exercices.get(i).getId(), i);
        }
        var p = parametresService.getParametres();
        BigDecimal forfaitS = valeur(p.getMontantSolidarite());

        Map<String, Map<Integer, BigDecimal>> sol = new HashMap<>();
        Map<String, Map<Integer, BigDecimal>> renf = new HashMap<>();
        Map<String, Map<Integer, BigDecimal>> insc = new HashMap<>();
        for (Versement v : versementRepository.findByStatut(StatutVersement.accepte)) {
            Map<String, Map<Integer, BigDecimal>> cible = v.getRaison() == null ? null : switch (v.getRaison()) {
                case solidarite -> sol;
                case renflouement -> renf;
                case inscription -> insc;
                default -> null;
            };
            ajouter(cible, v.getMembre(), v.getExercice(), v.getMontant(), rang);
        }
        // Dettes recouvrées sur l'épargne : inscrites au journal seulement, sans versement.
        for (Operation o : operationRepository.findByReferenceTypeStartingWith("recouvrement")) {
            Map<String, Map<Integer, BigDecimal>> cible = o.getTypeOperation() == TypeOperation.SOLIDARITE ? sol
                    : o.getTypeOperation() == TypeOperation.RENFLOUEMENT ? renf : null;
            ajouter(cible, o.getMembre(), o.getExercice(), o.getMontant(), rang);
        }
        Map<String, Map<Integer, BigDecimal>> parts = new HashMap<>();
        BigDecimal partExercice = null;
        for (Renflouement rf : renflouementRepository.findAll()) {
            Integer r = rang.get(rf.getExercice().getId());
            if (r == null) {
                continue;
            }
            BigDecimal part = valeur(rf.getPartSolidarite()).add(valeur(rf.getPartInscription()));
            parts.computeIfAbsent(rf.getMembre().getId(), k -> new HashMap<>()).merge(r, part, BigDecimal::add);
            if (r == ix) {
                partExercice = part;
            }
        }

        List<LigneBilan> lignes = new ArrayList<>();
        for (Membre m : membreRepository.findAll()) {
            Map<Integer, BigDecimal> s = sol.getOrDefault(m.getId(), Map.of());
            Map<Integer, BigDecimal> rv = renf.getOrDefault(m.getId(), Map.of());
            Map<Integer, BigDecimal> iv = insc.getOrDefault(m.getId(), Map.of());
            Map<Integer, BigDecimal> pt = parts.getOrDefault(m.getId(), Map.of());
            boolean nouveau = ix == 0 || (m.getDateCreation() != null && x.getDateOuverture() != null
                    && !m.getDateCreation().isBefore(x.getDateOuverture()));
            // Dette à l'ouverture = dette d'aujourd'hui + paiements reçus depuis − parts ajoutées depuis.
            Mouvements mv = new Mouvements(
                    valeur(m.getDetteSolidarite()).add(depuis(s, ix)),
                    valeur(m.getDetteRenflouement()).add(depuis(rv, ix)).subtract(depuis(pt, ix)),
                    valeur(m.getDetteInscription()).add(depuis(iv, ix)),
                    s.getOrDefault(ix, BigDecimal.ZERO), rv.getOrDefault(ix, BigDecimal.ZERO),
                    iv.getOrDefault(ix, BigDecimal.ZERO), pt.getOrDefault(ix, BigDecimal.ZERO));
            lignes.add(ligneBilan(m.getId(), m.getNom(), m.getPrenom(), m.getEtat(), nouveau, forfaitS, mv));
        }
        lignes.sort(Comparator.comparing((LigneBilan l) -> l.nom() == null ? "" : l.nom(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(l -> l.prenom() == null ? "" : l.prenom(), String.CASE_INSENSITIVE_ORDER));
        int annee = x.getDateOuverture() != null ? x.getDateOuverture().getYear() : java.time.Year.now().getValue();
        return new BilanMembres(x.getId(), annee, x.getDateOuverture(), "en cours".equals(x.getStatut()),
                forfaitS, partExercice, ix == 0, lignes);
    }

    @Transactional(readOnly = true)
    public Suivi suivi(String exerciceId, String membreId) {
        List<Exercice> exercices = new ArrayList<>(exerciceRepository.findAllByOrderByDateOuvertureDesc());
        Collections.reverse(exercices); // du plus ancien au plus récent
        int ix = -1;
        for (int i = 0; i < exercices.size(); i++) {
            if (exercices.get(i).getId().equals(exerciceId)) {
                ix = i;
            }
        }
        if (ix < 0) {
            throw new IllegalArgumentException("Cet exercice n'existe pas.");
        }
        Exercice x = exercices.get(ix);
        Exercice precedent = ix > 0 ? exercices.get(ix - 1) : null;
        Map<String, Integer> rang = new HashMap<>();
        for (int i = 0; i < exercices.size(); i++) {
            rang.put(exercices.get(i).getId(), i);
        }
        boolean enCours = "en cours".equals(x.getStatut());
        BigDecimal solidariteDue = valeur(parametresService.getParametres().getMontantSolidarite());

        // Versements acceptés de solidarité et de renflouement, par membre → rang d'exercice → montant.
        Map<String, Map<Integer, BigDecimal>> versesSol = new HashMap<>();
        Map<String, Map<Integer, BigDecimal>> versesRenf = new HashMap<>();
        for (Versement v : versementRepository.findByStatut(StatutVersement.accepte)) {
            Map<String, Map<Integer, BigDecimal>> cible = v.getRaison() == RaisonVersement.solidarite ? versesSol
                    : v.getRaison() == RaisonVersement.renflouement ? versesRenf : null;
            Integer r = v.getExercice() != null ? rang.get(v.getExercice().getId()) : null;
            if (cible == null || r == null || v.getMembre() == null) {
                continue;
            }
            cible.computeIfAbsent(v.getMembre().getId(), k -> new HashMap<>()).merge(r, valeur(v.getMontant()), BigDecimal::add);
        }
        // Parts de renflouement calculées à la clôture de chaque exercice.
        Map<String, Map<Integer, BigDecimal>> partsRenf = new HashMap<>();
        for (Renflouement rf : renflouementRepository.findAll()) {
            Integer r = rang.get(rf.getExercice().getId());
            if (r == null) {
                continue;
            }
            partsRenf.computeIfAbsent(rf.getMembre().getId(), k -> new HashMap<>())
                    .merge(r, valeur(rf.getPartSolidarite()).add(valeur(rf.getPartInscription())), BigDecimal::add);
        }

        final int rx = ix;
        List<Ligne> lignes = new ArrayList<>();
        List<Membre> membres = membreId != null && !membreId.isBlank()
                ? membreRepository.findById(membreId).map(List::of).orElse(List.of())
                : membreRepository.findAll();
        for (Membre m : membres) {
            Map<Integer, BigDecimal> sol = versesSol.getOrDefault(m.getId(), Map.of());
            Map<Integer, BigDecimal> renf = versesRenf.getOrDefault(m.getId(), Map.of());
            Map<Integer, BigDecimal> parts = partsRenf.getOrDefault(m.getId(), Map.of());

            // Solidarité : un montant unique dû, payable en plusieurs fois.
            BigDecimal solEtatPrec = rx > 0 ? sol.getOrDefault(rx - 1, BigDecimal.ZERO) : BigDecimal.ZERO;
            BigDecimal solDettePrec = rx > 0 ? positif(solidariteDue.subtract(cumul(sol, rx - 1))) : BigDecimal.ZERO;
            BigDecimal solVerse = sol.getOrDefault(rx, BigDecimal.ZERO);
            BigDecimal solDette = enCours ? valeur(m.getDetteSolidarite()) : positif(solidariteDue.subtract(cumul(sol, rx)));

            // Renflouement : parts des exercices clôturés, payées par versements.
            BigDecimal renfEtatPrec = rx > 0 ? renf.getOrDefault(rx - 1, BigDecimal.ZERO) : BigDecimal.ZERO;
            BigDecimal renfDettePrec = rx > 0 ? positif(cumul(parts, rx - 1).subtract(cumul(renf, rx - 1))) : BigDecimal.ZERO;
            BigDecimal renfVerse = renf.getOrDefault(rx, BigDecimal.ZERO);
            BigDecimal renfDette = enCours ? valeur(m.getDetteRenflouement()) : positif(cumul(parts, rx).subtract(cumul(renf, rx)));

            lignes.add(new Ligne(m.getId(), m.getNom(), m.getPrenom(), m.getEtat(),
                    new Poste(solEtatPrec, solDettePrec, solVerse, solDette, solEtatPrec.add(solVerse).subtract(solDettePrec)),
                    new Poste(renfEtatPrec, renfDettePrec, renfVerse, renfDette, renfEtatPrec.add(renfVerse).subtract(renfDettePrec))));
        }
        lignes.sort(Comparator.comparing((Ligne l) -> l.nom() == null ? "" : l.nom(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(l -> l.prenom() == null ? "" : l.prenom(), String.CASE_INSENSITIVE_ORDER));
        return new Suivi(x.getId(), x.getDateOuverture(), precedent != null ? precedent.getId() : null,
                precedent != null ? precedent.getDateOuverture() : null, enCours, lignes);
    }

    private static void ajouter(Map<String, Map<Integer, BigDecimal>> cible, Membre membre, Exercice exercice,
                                BigDecimal montant, Map<String, Integer> rang) {
        Integer r = exercice != null ? rang.get(exercice.getId()) : null;
        if (cible != null && r != null && membre != null) {
            cible.computeIfAbsent(membre.getId(), k -> new HashMap<>()).merge(r, valeur(montant), BigDecimal::add);
        }
    }

    /** Somme des montants des exercices de rang ≥ r. */
    private static BigDecimal depuis(Map<Integer, BigDecimal> parRang, int r) {
        return parRang.entrySet().stream().filter(e -> e.getKey() >= r).map(Map.Entry::getValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Somme des montants des exercices de rang ≤ r. */
    private static BigDecimal cumul(Map<Integer, BigDecimal> parRang, int r) {
        return parRang.entrySet().stream().filter(e -> e.getKey() <= r).map(Map.Entry::getValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal positif(BigDecimal v) {
        return v.signum() < 0 ? BigDecimal.ZERO : v;
    }

    private static BigDecimal valeur(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }
}
