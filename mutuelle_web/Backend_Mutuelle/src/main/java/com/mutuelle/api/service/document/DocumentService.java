package com.mutuelle.api.service.document;

import com.mutuelle.api.dto.BilanResponse;
import com.mutuelle.api.dto.DettesResponse;
import com.mutuelle.api.dto.OperationResponse;
import com.mutuelle.api.entity.*;
import com.mutuelle.api.repository.DepenseRepository;
import com.mutuelle.api.repository.ExerciceRepository;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.PretRepository;
import com.mutuelle.api.repository.SessionReunionRepository;
import com.mutuelle.api.service.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Documents de la mutuelle, produits par le serveur en PDF :
 * bilan des membres, bilan des caisses, journal des opérations, relevé d'un membre, liste des membres, suivi annuel.
 */
@Service
public class DocumentService {

    public enum Format { PDF }

    /** Fichier prêt à télécharger. */
    public record Fichier(String nom, String typeMime, byte[] contenu) {}

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter JOUR_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Autowired private BilanService bilanService;
    @Autowired private JournalOperationService journal;
    @Autowired private MembreRepository membreRepository;
    @Autowired private ExerciceRepository exerciceRepository;
    @Autowired private SessionReunionRepository sessionRepository;
    @Autowired private DettesMembreService dettesService;
    @Autowired private SuiviAnnuelService suiviAnnuelService;
    @Autowired private ApparenceService apparenceService;
    @Autowired private ParametresGenerauxService parametresService;
    @Autowired private DepenseRepository depenseRepository;
    @Autowired private PretRepository pretRepository;

    public static Format format(String f) {
        if (f == null || f.isBlank() || f.equalsIgnoreCase("pdf")) return Format.PDF;
        throw new IllegalArgumentException("Seul le format PDF est disponible.");
    }

    public Fichier rendre(DocumentMutuelle doc, Format format) {
        doc.couleur = couleurDuTheme();
        return new Fichier(doc.nomFichier + ".pdf", "application/pdf", PdfRenderer.rendre(doc));
    }

    // ─────────────────────────────── Documents ───────────────────────────────

    @Transactional(readOnly = true)
    public DocumentMutuelle bilan(String portee, String id) {
        BilanResponse b = bilanService.bilanParPortee(portee, id);
        DocumentMutuelle doc = new DocumentMutuelle("Bilan des caisses — " + texte(b.getPorteeLibelle()), periode(b.getPeriode()),
                "bilan-caisses-" + (portee == null ? "global" : portee));
        doc.section("Synthèse")
                .paire("Total des entrées", fcfa(b.getTotalEntrees()))
                .paire("Total des sorties", fcfa(b.getTotalSorties()))
                .paireForte("Résultat de la période", fcfa(b.getResultat()));
        List<List<String>> natures = new ArrayList<>();
        if (b.getNatures() != null) {
            for (BilanResponse.LigneNature n : b.getNatures()) {
                natures.add(List.of(libelleType(n.getType()), sens(n.getSens()), String.valueOf(n.getNombre()), fcfa(n.getMontant())));
            }
        }
        doc.section("Ventilation par nature")
                .tableau(List.of("Nature", "Sens", "Écritures", "Montant"), natures, false, false, true, true);
        ParametresGeneraux p = parametresService.getParametres();
        doc.section("Soldes actuels des caisses")
                .paire("Caisse inscription", fcfa(p.getCaisseInscriptions()))
                .paire("Caisse solidarité", fcfa(p.getCaisseSolidarites()))
                .paire("Caisse épargne", fcfa(p.getCaisseEpargnes()))
                .paireForte("Total des caisses", fcfa(nz(p.getCaisseInscriptions()).add(nz(p.getCaisseSolidarites())).add(nz(p.getCaisseEpargnes()))));
        boolean parExercice = BilanService.PORTEE_EXERCICE.equals(b.getPortee());
        if (parExercice || BilanService.PORTEE_GLOBAL.equals(b.getPortee())) {
            depensesEtEmprunts(doc, parExercice ? b.getPorteeId() : null);
        }
        if (b.getDettes() != null) {
            doc.section("Dettes des membres")
                    .paire("Inscription", fcfa(b.getDettes().getDetteInscription()))
                    .paire("Solidarité", fcfa(b.getDettes().getDetteSolidarite()))
                    .paire("Renflouement", fcfa(b.getDettes().getDetteRenflouement()))
                    .paire("Emprunts (reste dû)", fcfa(b.getDettes().getDetteEmprunt()))
                    .paireForte("Total", fcfa(b.getDettes().getTotal()));
        }
        if (b.getEffectifs() != null) {
            doc.section("Effectifs")
                    .paire("Membres enregistrés", String.valueOf(b.getEffectifs().getTotal()))
                    .paire("Membres actifs", String.valueOf(b.getEffectifs().getActifs()))
                    .paire("Membres inactifs", String.valueOf(b.getEffectifs().getInactifs()));
        }
        doc.piedDePage = "Les montants proviennent du journal des opérations validées et des soldes enregistrés.";
        return doc;
    }

    /** Dépenses de fonctionnement, aides versées et emprunts d'un exercice (ou de tous si {@code null}). */
    private void depensesEtEmprunts(DocumentMutuelle doc, String exerciceId) {
        List<Depense> depenses = exerciceId != null ? depenseRepository.findByExerciceIdOrderByDateDepenseDesc(exerciceId)
                : depenseRepository.findAllByOrderByDateDepenseDesc();
        List<List<String>> lignes = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Depense d : depenses) {
            lignes.add(List.of(date(d.getDateDepense(), JOUR), libelleNature(d.getNature()), texte(d.getLibelle()), fcfa(d.getMontant())));
            total = total.add(nz(d.getMontant()));
        }
        if (!lignes.isEmpty()) lignes.add(List.of("Total", "", "", fcfa(total)));
        doc.section("Dépenses").tableau(List.of("Date", "Nature", "Libellé", "Montant"), lignes, false, false, false, true).avecTotaux();

        lignes = new ArrayList<>();
        total = BigDecimal.ZERO;
        for (Operation o : journal.rechercher(TypeOperation.AIDE, null, exerciceId, null, null, null)) {
            lignes.add(List.of(date(o.getDateOperation(), JOUR), o.getMembre() == null ? "" : nom(o.getMembre()), texte(o.getLibelle()), fcfa(o.getMontant())));
            total = total.add(nz(o.getMontant()));
        }
        if (!lignes.isEmpty()) lignes.add(List.of("Total", "", "", fcfa(total)));
        doc.section("Aides versées").tableau(List.of("Date", "Membre", "Libellé", "Montant"), lignes, false, false, false, true).avecTotaux();

        lignes = new ArrayList<>();
        total = BigDecimal.ZERO;
        BigDecimal reste = BigDecimal.ZERO;
        for (Pret pret : pretRepository.findAllByOrderByDatePretDesc()) {
            if (exerciceId != null && (pret.getExercice() == null || !exerciceId.equals(pret.getExercice().getId()))) continue;
            boolean rembourse = "rembourse".equals(pret.getStatut());
            BigDecimal du = rembourse ? BigDecimal.ZERO : nz(pret.getMontantARembourser());
            lignes.add(List.of(pret.getMembre() == null ? "" : nom(pret.getMembre()), date(pret.getDatePret(), JOUR), fcfa(pret.getMontant()),
                    fcfa(du), date(pret.getDateEcheance(), JOUR), rembourse ? "Remboursé" : "En cours"));
            total = total.add(nz(pret.getMontant()));
            reste = reste.add(du);
        }
        if (!lignes.isEmpty()) lignes.add(List.of("Total", "", fcfa(total), fcfa(reste), "", ""));
        doc.section("Emprunts").tableau(List.of("Membre", "Date", "Montant", "Reste dû", "Échéance", "Statut"), lignes,
                false, false, true, true, false, false).avecTotaux();
    }

    private static String libelleNature(NatureDepense n) {
        return n == null ? "" : switch (n) {
            case AGAPE -> "Agapè";
            case PRIME_BUREAU -> "Prime du bureau";
            case AUTRE_FONCTIONNEMENT -> "Autre dépense";
        };
    }

    @Transactional(readOnly = true)
    public DocumentMutuelle historique(String exerciceId, String sessionId, String sens) {
        SensOperation s = sens == null || sens.isBlank() ? null : SensOperation.valueOf(sens.trim().toUpperCase());
        List<OperationResponse> ops = journal.rechercher(null, s, vide(exerciceId), vide(sessionId), null, null).stream()
                .map(OperationResponse::depuis)
                .sorted(Comparator.comparing(OperationResponse::getDateOperation, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        String portee = "Toutes les opérations";
        if (vide(sessionId) != null) {
            portee = sessionRepository.findById(sessionId)
                    .map(x -> "Session n° " + x.getNumero() + " du " + x.getDateSession().format(JOUR)).orElse("Session");
        } else if (vide(exerciceId) != null) {
            portee = exerciceRepository.findById(exerciceId).map(this::libelleExercice).orElse("Exercice");
        }
        if (s != null) portee += s == SensOperation.ENTREE ? " · entrées" : " · sorties";
        DocumentMutuelle doc = new DocumentMutuelle("Journal des opérations", portee, "historique");
        BigDecimal entrees = BigDecimal.ZERO, sorties = BigDecimal.ZERO;
        List<List<String>> lignes = new ArrayList<>();
        for (OperationResponse o : ops) {
            boolean entree = "ENTREE".equals(o.getSens());
            if (entree) entrees = entrees.add(nz(o.getMontant())); else sorties = sorties.add(nz(o.getMontant()));
            lignes.add(List.of(date(o.getDateOperation(), JOUR_HEURE), libelleType(o.getType()), texte(o.getMembreNom()),
                    texte(o.getLibelle()), (entree ? "+ " : "- ") + fcfa(o.getMontant())));
        }
        doc.section("Synthèse")
                .paire("Écritures", String.valueOf(ops.size()))
                .paire("Entrées", fcfa(entrees))
                .paire("Sorties", fcfa(sorties))
                .paireForte("Solde", fcfa(entrees.subtract(sorties)));
        doc.section("Opérations").tableau(List.of("Date", "Nature", "Membre", "Libellé", "Montant"), lignes, false, false, false, false, true);
        return doc;
    }

    @Transactional(readOnly = true)
    public DocumentMutuelle releve(String membreId) {
        Membre m = membreRepository.findById(membreId)
                .orElseThrow(() -> new IllegalArgumentException("Membre introuvable."));
        DettesResponse d = dettesService.dettesDuMembre(membreId);
        DocumentMutuelle doc = new DocumentMutuelle("Relevé de compte", nom(m) + " · " + texte(m.getCouriel()), "releve-" + slug(nom(m)));
        doc.section("Situation")
                .paire("État", etat(m.getEtat()))
                .paireForte("Épargne", fcfa(m.getEpargne()))
                .paire("Dont intérêts", fcfa(m.getInteret()));
        doc.section("Ce que je dois")
                .paire("Inscription", fcfa(d.getDetteInscription()))
                .paire("Solidarité", fcfa(d.getDetteSolidarite()))
                .paire("Renflouement", fcfa(d.getDetteRenflouement()))
                .paire("Emprunt", fcfa(d.getDetteEmprunt()))
                .paireForte("Total", fcfa(d.getTotal()));
        List<List<String>> lignes = journal.historiqueDuMembre(membreId).stream()
                .sorted(Comparator.comparing(Operation::getDateOperation, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(o -> List.of(date(o.getDateOperation(), JOUR), libelleType(o.getTypeOperation().name()), texte(o.getLibelle()),
                        (o.getSens() == SensOperation.ENTREE ? "+ " : "- ") + fcfa(o.getMontant())))
                .toList();
        doc.section("Mes opérations").tableau(List.of("Date", "Nature", "Libellé", "Montant"), lignes, false, false, false, true);
        return doc;
    }

    @Transactional(readOnly = true)
    public DocumentMutuelle membres() {
        List<Membre> liste = membreRepository.findAll().stream()
                .sorted(Comparator.comparing((Membre x) -> texte(x.getNom()).toLowerCase(Locale.FRENCH))).toList();
        DocumentMutuelle doc = new DocumentMutuelle("Liste des membres", liste.size() + " membre(s)", "membres");
        List<List<String>> lignes = liste.stream()
                .map(x -> List.of(nom(x), texte(x.getTelephone()), etat(x.getEtat()), fcfa(x.getEpargne()), fcfa(x.getDette())))
                .toList();
        doc.section("Membres").tableau(List.of("Nom", "Téléphone", "État", "Épargne", "Emprunt dû"), lignes, false, false, false, true, true);
        return doc;
    }

    /** Bilan des membres : un tableau par membre (fond de solidarité, inscription et renflouement, dette totale, situation). */
    @Transactional(readOnly = true)
    public DocumentMutuelle bilanMembres(String exerciceId) {
        SuiviAnnuelService.BilanMembres b = suiviAnnuelService.bilanMembres(exerciceId);
        int n = b.annee();
        DocumentMutuelle doc = new DocumentMutuelle("Bilan des membres — exercice " + n,
                "Exercice ouvert le " + date(b.dateOuverture(), JOUR) + (b.enCours() ? " (en cours)" : " (clôturé)"),
                "bilan-membres-" + n);
        doc.paysage = true;
        List<List<String>> lignes = new ArrayList<>();
        BigDecimal[] totaux = new BigDecimal[9];
        java.util.Arrays.fill(totaux, BigDecimal.ZERO);
        int i = 1;
        for (SuiviAnnuelService.LigneBilan l : b.lignes()) {
            BigDecimal[] v = {l.etatDebut(), l.dette(), l.versement(), l.detteSolidarite(), l.detteFinPrecedente(),
                    l.etatRenflouement(), l.resteRenflouement(), l.detteTotale()};
            List<String> ligne = new ArrayList<>(List.of(String.valueOf(i++), (texte(l.nom()) + " " + texte(l.prenom())).trim()));
            for (int k = 0; k < v.length; k++) {
                ligne.add(montant(v[k]));
                totaux[k] = totaux[k].add(v[k]);
            }
            ligne.add(etat(l.etat()) + (l.nouveau() && !b.premierExercice() ? " · nouveau membre" : ""));
            lignes.add(ligne);
        }
        if (!lignes.isEmpty()) {
            List<String> total = new ArrayList<>(List.of("", "Total"));
            for (int k = 0; k < 8; k++) total.add(montant(totaux[k]));
            total.add("");
            lignes.add(total);
        }
        String part = b.partRenflouement() != null ? montant(b.partRenflouement()) : null;
        doc.section("Situation des membres")
                .groupes(List.of(
                        new DocumentMutuelle.Groupe("", null, null, 2, false),
                        new DocumentMutuelle.Groupe("Fond Solidarité", "montant forfait", montant(b.forfaitSolidarite()), 4, false),
                        new DocumentMutuelle.Groupe("Inscription et renflouement",
                                part != null ? "forfait " + n : "forfait " + n + " : calculé à la clôture", part, 3, true),
                        new DocumentMutuelle.Groupe("", null, null, 2, false)))
                .tableau(List.of("N°", "Nom et Prénom", "État début " + n, "Dette", "Versement " + n, "Dette Solidarité",
                                "Dette fin " + (n - 1), "État Renflouement " + n, "Reste renflouement (fin " + n + ")",
                                "Dette Totale", "Situation actuelle dans la MEPY"),
                        lignes, false, false, true, true, true, true, true, true, true, true, false)
                .largeurs(3f, 15f, 8f, 7.5f, 8f, 8.5f, 8f, 9f, 9.5f, 8.5f, 15f)
                .avecTotaux();
        doc.piedDePage = "Dette = forfait solidarité - État début ; Dette Solidarité = Dette - Versement " + n
                + ". Dette fin " + (n - 1) + " : arriérés d'inscription, de renflouement et de solidarité au-delà du forfait. "
                + "Reste renflouement = Dette fin " + (n - 1) + " + part de renflouement - État Renflouement " + n
                + " (nouveau membre : plus l'inscription encore due). Dette Totale = Dette Solidarité + Reste renflouement.";
        return doc;
    }

    @Transactional(readOnly = true)
    public DocumentMutuelle suiviAnnuel(String exerciceId) {
        SuiviAnnuelService.Suivi s = suiviAnnuelService.suivi(exerciceId, null);
        DocumentMutuelle doc = new DocumentMutuelle("Suivi annuel solidarité et renflouement",
                "Exercice ouvert le " + date(s.dateOuverture(), JOUR), "suivi-annuel");
        for (String poste : List.of("Solidarité", "Renflouement")) {
            List<List<String>> lignes = s.lignes().stream().map(l -> {
                SuiviAnnuelService.Poste p = poste.equals("Solidarité") ? l.solidarite() : l.renflouement();
                return List.of((texte(l.prenom()) + " " + texte(l.nom())).trim(), fcfa(p.etatPrecedent()), fcfa(p.dettePrecedente()),
                        fcfa(p.verse()), fcfa(p.dette()));
            }).toList();
            doc.section(poste).tableau(List.of("Membre", "Versé l'exercice passé", "Dette de l'exercice passé",
                    "Versé cet exercice", "Dette de l'exercice actuel"), lignes, false, true, true, true, true);
        }
        return doc;
    }

    // ─────────────────────────────── Outils ───────────────────────────────

    private String couleurDuTheme() {
        ApparenceService.Apparence a = apparenceService.lire();
        return switch (a.palette()) {
            case "orange-vif" -> "#E73E01";
            case "orange-clair" -> "#E07B39";
            case "bleu-vert" -> "#1F5FA8";
            case "vert" -> "#1E6048";
            case "personnalise" -> a.primaire() != null ? a.primaire() : "#B85A1C";
            default -> "#B85A1C";
        };
    }

    private String libelleExercice(Exercice e) {
        return "Exercice du " + date(e.getDateOuverture(), JOUR) + " au "
                + date(e.getDateFinPrevue() != null ? e.getDateFinPrevue() : e.getDateFermeture(), JOUR);
    }

    /** Montant en FCFA, espaces ordinaires (compatibles avec les polices standard du PDF). */
    static String fcfa(BigDecimal v) {
        BigDecimal n = nz(v).setScale(0, RoundingMode.HALF_UP);
        String s = String.format(Locale.US, "%,d", n.longValue()).replace(',', ' ');
        return s + " FCFA";
    }

    private static BigDecimal nz(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }
    private static String texte(String s) { return s == null ? "" : s; }
    private static String montant(BigDecimal v) {
        java.text.DecimalFormatSymbols sy = new java.text.DecimalFormatSymbols(Locale.FRENCH);
        sy.setGroupingSeparator(' ');
        return new java.text.DecimalFormat("#,##0", sy).format(nz(v));
    }
    private static String vide(String s) { return s == null || s.isBlank() ? null : s; }
    private static String date(LocalDateTime d, DateTimeFormatter f) { return d == null ? "—" : d.format(f); }
    private static String nom(Membre m) { return (texte(m.getPrenom()) + " " + texte(m.getNom())).trim(); }
    private static String slug(String s) { return s.toLowerCase(Locale.FRENCH).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", ""); }
    private static String sens(String s) { return "ENTREE".equals(s) ? "Entrée" : "SORTIE".equals(s) ? "Sortie" : texte(s); }

    private static String etat(String e) {
        if (e == null) return "";
        return switch (e) {
            case "a jour" -> "À jour";
            case "en retard" -> "En retard";
            case "non a jour" -> "Non à jour";
            default -> e.substring(0, 1).toUpperCase() + e.substring(1);
        };
    }

    private static String libelleType(String type) {
        if (type == null) return "";
        return switch (type) {
            case "INSCRIPTION" -> "Inscription";
            case "SOLIDARITE" -> "Solidarité";
            case "EPARGNE" -> "Épargne";
            case "RETRAIT" -> "Retrait";
            case "PRET" -> "Emprunt";
            case "REMBOURSEMENT" -> "Remboursement";
            case "AIDE" -> "Aide";
            case "AGAPE" -> "Agapè";
            case "INTERET" -> "Intérêt";
            case "PENALITE" -> "Pénalité";
            case "RENFLOUEMENT" -> "Renflouement";
            case "DEPENSE_FONCTIONNEMENT" -> "Dépense de fonctionnement";
            default -> type;
        };
    }

    private static String periode(BilanResponse.Periode p) {
        if (p == null || (p.getDebut() == null && p.getFin() == null)) return "Aucune opération sur la période";
        return "Du " + date(p.getDebut(), JOUR) + " au " + date(p.getFin(), JOUR);
    }
}
