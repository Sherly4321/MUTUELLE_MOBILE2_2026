package com.mutuelle.api.service.document;

import com.mutuelle.api.dto.BilanResponse;
import com.mutuelle.api.dto.DettesResponse;
import com.mutuelle.api.dto.OperationResponse;
import com.mutuelle.api.entity.*;
import com.mutuelle.api.repository.ExerciceRepository;
import com.mutuelle.api.repository.MembreRepository;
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
 * Documents de la mutuelle (lot 12), produits par le serveur en PDF ou en Word :
 * bilans, journal des opérations, relevé d'un membre, liste des membres, suivi annuel.
 */
@Service
public class DocumentService {

    public enum Format { PDF, DOCX }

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

    public static Format format(String f) {
        if (f == null || f.isBlank() || f.equalsIgnoreCase("pdf")) return Format.PDF;
        if (f.equalsIgnoreCase("docx") || f.equalsIgnoreCase("word")) return Format.DOCX;
        throw new IllegalArgumentException("Format inconnu : " + f + " (pdf ou docx).");
    }

    public Fichier rendre(DocumentMutuelle doc, Format format) {
        doc.couleur = couleurDuTheme();
        return format == Format.DOCX
                ? new Fichier(doc.nomFichier + ".docx",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document", DocxRenderer.rendre(doc))
                : new Fichier(doc.nomFichier + ".pdf", "application/pdf", PdfRenderer.rendre(doc));
    }

    // ─────────────────────────────── Documents ───────────────────────────────

    @Transactional(readOnly = true)
    public DocumentMutuelle bilan(String portee, String id) {
        BilanResponse b = bilanService.bilanParPortee(portee, id);
        DocumentMutuelle doc = new DocumentMutuelle("Bilan — " + texte(b.getPorteeLibelle()), periode(b.getPeriode()),
                "bilan-" + (portee == null ? "global" : portee));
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
        if (b.getCaisses() != null) {
            doc.section("Soldes des caisses")
                    .paire("Caisse inscription", fcfa(b.getCaisses().getInscription()))
                    .paire("Caisse solidarité", fcfa(b.getCaisses().getSolidarite()))
                    .paire("Caisse épargne", fcfa(b.getCaisses().getEpargne()))
                    .paireForte("Total des caisses", fcfa(b.getCaisses().getTotal()));
        }
        if (b.getDettes() != null) {
            doc.section("Dettes des membres")
                    .paire("Inscription", fcfa(b.getDettes().getDetteInscription()))
                    .paire("Solidarité", fcfa(b.getDettes().getDetteSolidarite()))
                    .paire("Emprunts (reste dû)", fcfa(b.getDettes().getDetteEmprunt()))
                    .paireForte("Total", fcfa(b.getDettes().getTotal()));
        }
        if (b.getPretsEnCours() != null) {
            doc.section("Emprunts en cours")
                    .paire("Nombre", String.valueOf(b.getPretsEnCours().getNombre()))
                    .paire("Montant prêté", fcfa(b.getPretsEnCours().getMontantTotal()))
                    .paireForte("Reste dû", fcfa(b.getPretsEnCours().getResteDu()));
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
