package com.mutuelle.api.service;

import com.mutuelle.api.dto.BilanResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Export imprimable du bilan — lot L12 (besoin BF-14).
 *
 * <p>Le document est produit <strong>par le serveur</strong> à partir du
 * {@link BilanResponse} déjà calculé : le client ne recompose aucun total, il
 * se contente d'afficher, d'imprimer ou de partager le fichier reçu
 * (Contrat API API-02 §6.9).</p>
 *
 * <p>Le format retenu est un document HTML autonome, prêt à l'impression :
 * il ne dépend d'aucune ressource externe, s'ouvre tel quel dans un
 * navigateur et se convertit en PDF par la fonction d'impression du système,
 * côté mobile comme côté web. Le choix d'un rendu PDF natif côté serveur
 * suppose une dépendance supplémentaire au projet : il est consigné comme
 * point ouvert dans la fiche du lot, sans modifier le chemin public.</p>
 */
@Service
public class BilanExportService {

    private static final DateTimeFormatter HORODATAGE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm");

    /** Type MIME du document produit. */
    public static final String TYPE_MIME = "text/html; charset=UTF-8";

    /** Nom de fichier proposé au téléchargement. */
    public String nomFichier(BilanResponse bilan) {
        String portee = bilan.getPortee() != null ? bilan.getPortee() : "bilan";
        String suffixe = bilan.getPorteeId() != null
                ? "-" + bilan.getPorteeId().replaceAll("[^A-Za-z0-9_-]", "")
                : "";
        return "bilan-" + portee + suffixe + ".html";
    }

    /** Construit le document imprimable complet. */
    public String produire(BilanResponse bilan) {
        StringBuilder html = new StringBuilder(4096);
        html.append("<!DOCTYPE html>\n")
                .append("<html lang=\"fr\">\n<head>\n")
                .append("<meta charset=\"UTF-8\">\n")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
                .append("<title>").append(echapper(bilan.getPorteeLibelle())).append("</title>\n")
                .append(styles())
                .append("</head>\n<body>\n");

        html.append("<header>\n")
                .append("<h1>Mutuelle — ").append(echapper(bilan.getPorteeLibelle())).append("</h1>\n")
                .append("<p class=\"meta\">Portée : ").append(echapper(bilan.getPortee()));
        if (bilan.getPorteeId() != null) {
            html.append(" · Identifiant : ").append(echapper(bilan.getPorteeId()));
        }
        html.append("</p>\n")
                .append("<p class=\"meta\">Période : ").append(periode(bilan.getPeriode())).append("</p>\n")
                .append("<p class=\"meta\">Document produit par le serveur le ")
                .append(bilan.getCalculeLe() != null ? bilan.getCalculeLe().format(HORODATAGE) : "—")
                .append("</p>\n</header>\n");

        html.append(blocTotaux(bilan));
        html.append(blocNatures(bilan.getNatures()));

        if (bilan.getCaisses() != null) {
            html.append(table("Soldes des caisses", List.of(
                    ligne("Caisse Inscription", bilan.getCaisses().getInscription()),
                    ligne("Caisse Solidarité", bilan.getCaisses().getSolidarite()),
                    ligne("Caisse Épargne", bilan.getCaisses().getEpargne()),
                    ligne("Total des caisses", bilan.getCaisses().getTotal()))));
        }
        if (bilan.getTresor() != null) {
            html.append(table("Trésor de la mutuelle", List.of(
                    ligne("Cumul des épargnes", bilan.getTresor().getTotalEpargnes()),
                    ligne("Cumul des intérêts acquis", bilan.getTresor().getTotalInterets()))));
        }
        if (bilan.getDettes() != null) {
            html.append(table("Dettes des membres", List.of(
                    ligne("Dette d'inscription", bilan.getDettes().getDetteInscription()),
                    ligne("Dette de solidarité", bilan.getDettes().getDetteSolidarite()),
                    ligne("Dette de renflouement", bilan.getDettes().getDetteRenflouement()),
                    ligne("Reste dû d'emprunt", bilan.getDettes().getDetteEmprunt()),
                    ligne("Total des dettes", bilan.getDettes().getTotal()))));
        }
        if (bilan.getPretsEnCours() != null) {
            html.append(table("Prêts en cours", List.of(
                    ligneTexte("Nombre de prêts non soldés",
                            String.valueOf(bilan.getPretsEnCours().getNombre())),
                    ligne("Montant prêté", bilan.getPretsEnCours().getMontantTotal()),
                    ligne("Reste dû", bilan.getPretsEnCours().getResteDu()))));
        }
        if (bilan.getEffectifs() != null) {
            html.append(table("Effectifs", List.of(
                    ligneTexte("Membres enregistrés", String.valueOf(bilan.getEffectifs().getTotal())),
                    ligneTexte("Membres actifs", String.valueOf(bilan.getEffectifs().getActifs())),
                    ligneTexte("Membres inactifs", String.valueOf(bilan.getEffectifs().getInactifs())))));
        }
        if (bilan.getSession() != null) {
            html.append(table("Session", List.of(
                    ligne("Agapè prélevé", bilan.getSession().getAgapePreleve()),
                    ligne("Aides versées", bilan.getSession().getAidesVersees()),
                    ligne("Intérêts accumulés", bilan.getSession().getInteretsAccumules()),
                    ligne("Intérêts redistribués", bilan.getSession().getInteretsRedistribues()))));
        }

        html.append("<footer><p>Les montants proviennent du journal des opérations validées ")
                .append("et des soldes persistés. Aucun total n'est recomposé à l'affichage.</p></footer>\n")
                .append("</body>\n</html>\n");

        return html.toString();
    }

    // ───────────────────────────────── Blocs ─────────────────────────────────

    private String blocTotaux(BilanResponse bilan) {
        return table("Synthèse", List.of(
                ligne("Total des entrées", bilan.getTotalEntrees()),
                ligne("Total des sorties", bilan.getTotalSorties()),
                ligne("Résultat de la période", bilan.getResultat())));
    }

    private String blocNatures(List<BilanResponse.LigneNature> natures) {
        StringBuilder bloc = new StringBuilder();
        bloc.append("<section>\n<h2>Ventilation par nature</h2>\n");
        if (natures == null || natures.isEmpty()) {
            bloc.append("<p class=\"vide\">Aucune opération enregistrée sur cette période.</p>\n</section>\n");
            return bloc.toString();
        }
        bloc.append("<table>\n<thead><tr>")
                .append("<th>Nature</th><th>Sens</th><th class=\"n\">Écritures</th><th class=\"n\">Montant</th>")
                .append("</tr></thead>\n<tbody>\n");
        for (BilanResponse.LigneNature ligne : natures) {
            bloc.append("<tr><td>").append(echapper(ligne.getType()))
                    .append("</td><td>").append(echapper(ligne.getSens()))
                    .append("</td><td class=\"n\">").append(ligne.getNombre())
                    .append("</td><td class=\"n\">").append(montant(ligne.getMontant()))
                    .append("</td></tr>\n");
        }
        bloc.append("</tbody>\n</table>\n</section>\n");
        return bloc.toString();
    }

    private String table(String titre, List<String[]> lignes) {
        StringBuilder bloc = new StringBuilder();
        bloc.append("<section>\n<h2>").append(echapper(titre)).append("</h2>\n<table>\n<tbody>\n");
        for (String[] ligne : lignes) {
            bloc.append("<tr><td>").append(echapper(ligne[0]))
                    .append("</td><td class=\"n\">").append(ligne[1])
                    .append("</td></tr>\n");
        }
        bloc.append("</tbody>\n</table>\n</section>\n");
        return bloc.toString();
    }

    private String[] ligne(String libelle, BigDecimal valeur) {
        return new String[]{libelle, montant(valeur)};
    }

    private String[] ligneTexte(String libelle, String valeur) {
        return new String[]{libelle, echapper(valeur)};
    }

    private String periode(BilanResponse.Periode periode) {
        if (periode == null || (periode.getDebut() == null && periode.getFin() == null)) {
            return "aucune opération sur la période";
        }
        String debut = periode.getDebut() != null ? periode.getDebut().format(HORODATAGE) : "—";
        String fin = periode.getFin() != null ? periode.getFin().format(HORODATAGE) : "—";
        return "du " + debut + " au " + fin;
    }

    /** Montant formaté en FCFA, séparateurs français. */
    private String montant(BigDecimal valeur) {
        BigDecimal montant = valeur != null ? valeur : BigDecimal.ZERO;
        return String.format(Locale.FRANCE, "%,.2f FCFA", montant);
    }

    private static String echapper(String texte) {
        if (texte == null) {
            return "—";
        }
        return texte.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private String styles() {
        return """
                <style>
                  :root { color-scheme: light; }
                  body { font-family: "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
                         margin: 24px; color: #1E293B; }
                  header { border-bottom: 3px solid #2563EB; padding-bottom: 12px; margin-bottom: 20px; }
                  h1 { font-size: 20px; margin: 0 0 6px; color: #1D4ED8; }
                  h2 { font-size: 15px; margin: 22px 0 8px; color: #1E293B; }
                  .meta { margin: 2px 0; font-size: 12px; color: #64748B; }
                  table { width: 100%; border-collapse: collapse; font-size: 13px; }
                  th, td { border: 1px solid #E2E8F0; padding: 6px 10px; text-align: left; }
                  th { background: #F1F5F9; font-weight: 600; }
                  td.n, th.n { text-align: right; font-variant-numeric: tabular-nums; }
                  tbody tr:nth-child(even) { background: #F8FAFC; }
                  .vide { font-size: 13px; color: #64748B; font-style: italic; }
                  footer { margin-top: 28px; border-top: 1px solid #E2E8F0; padding-top: 10px;
                           font-size: 11px; color: #64748B; }
                  @media print { body { margin: 0; } section { break-inside: avoid; } }
                </style>
                """;
    }
}
