package com.mutuelle.api.service.document;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Rendu Word (.docx, Office Open XML) d'un {@link DocumentMutuelle}, sans dépendance :
 * un fichier .docx est une archive zip de quelques fichiers XML.
 */
public final class DocxRenderer {

    private DocxRenderer() {}

    private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
            + " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"";

    public static byte[] rendre(DocumentMutuelle doc) {
        String couleur = doc.couleur.replace("#", "").toUpperCase();
        String fondEntete = eclaircir(couleur);
        StringBuilder b = new StringBuilder(8192);
        b.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<w:document ").append(W).append("><w:body>");
        paragraphe(b, "MUTUELLE ENSPY", 18, true, couleur, false, 0);
        paragraphe(b, doc.titre, 36, true, couleur, false, 60);
        if (doc.sousTitre != null) paragraphe(b, doc.sousTitre, 20, false, "444444", false, 0);
        paragraphe(b, "Document généré le " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm")),
                16, false, "888888", false, 0);

        for (DocumentMutuelle.Section s : doc.sections) {
            paragraphe(b, s.titre, 24, true, couleur, false, 280);
            if (!s.paires.isEmpty()) {
                debutTableau(b);
                for (DocumentMutuelle.Paire p : s.paires) {
                    b.append("<w:tr>");
                    cellule(b, p.libelle(), p.fort(), false, null);
                    cellule(b, p.valeur(), p.fort(), true, null);
                    b.append("</w:tr>");
                }
                b.append("</w:tbl>");
            }
            if (s.tableau != null) {
                DocumentMutuelle.Tableau t = s.tableau;
                if (t.lignes().isEmpty()) {
                    paragraphe(b, "Aucune donnée.", 16, false, "888888", false, 0);
                } else {
                    debutTableau(b);
                    b.append("<w:tr><w:trPr><w:tblHeader/></w:trPr>");
                    for (int i = 0; i < t.entetes().size(); i++) cellule(b, t.entetes().get(i), true, droite(t, i), fondEntete);
                    b.append("</w:tr>");
                    for (var ligne : t.lignes()) {
                        b.append("<w:tr>");
                        for (int i = 0; i < ligne.size(); i++) cellule(b, ligne.get(i), false, droite(t, i), null);
                        b.append("</w:tr>");
                    }
                    b.append("</w:tbl>");
                }
            }
            if (s.texte != null) paragraphe(b, s.texte, 16, false, "666666", false, 80);
        }
        if (doc.piedDePage != null) paragraphe(b, doc.piedDePage, 16, false, "666666", false, 240);

        b.append("<w:sectPr><w:footerReference w:type=\"default\" r:id=\"rIdPied\"/>")
                .append("<w:pgSz w:w=\"11906\" w:h=\"16838\"/>")
                .append("<w:pgMar w:top=\"1000\" w:right=\"900\" w:bottom=\"1000\" w:left=\"900\" w:header=\"500\" w:footer=\"500\" w:gutter=\"0\"/>")
                .append("</w:sectPr></w:body></w:document>");

        String pied = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:ftr " + W + "><w:p><w:pPr><w:jc w:val=\"center\"/></w:pPr>"
                + run("Mutuelle ENSPY · " + doc.titre + " · page ", 16, false, "888888")
                + "<w:r><w:rPr><w:sz w:val=\"16\"/><w:color w:val=\"888888\"/></w:rPr><w:fldChar w:fldCharType=\"begin\"/></w:r>"
                + "<w:r><w:rPr><w:sz w:val=\"16\"/><w:color w:val=\"888888\"/></w:rPr><w:instrText xml:space=\"preserve\"> PAGE </w:instrText></w:r>"
                + "<w:r><w:rPr><w:sz w:val=\"16\"/><w:color w:val=\"888888\"/></w:rPr><w:fldChar w:fldCharType=\"separate\"/></w:r>"
                + run("1", 16, false, "888888")
                + "<w:r><w:rPr><w:sz w:val=\"16\"/><w:color w:val=\"888888\"/></w:rPr><w:fldChar w:fldCharType=\"end\"/></w:r>"
                + "</w:p></w:ftr>";

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            ajouter(zip, "[Content_Types].xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                    + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                    + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                    + "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"
                    + "<Override PartName=\"/word/footer1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml\"/>"
                    + "<Override PartName=\"/docProps/core.xml\" ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/>"
                    + "</Types>");
            ajouter(zip, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>"
                    + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/>"
                    + "</Relationships>");
            ajouter(zip, "docProps/core.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\""
                    + " xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:title>" + xml(doc.titre) + "</dc:title>"
                    + "<dc:creator>Mutuelle ENSPY</dc:creator></cp:coreProperties>");
            ajouter(zip, "word/_rels/document.xml.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rIdPied\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer\" Target=\"footer1.xml\"/>"
                    + "</Relationships>");
            ajouter(zip, "word/document.xml", b.toString());
            ajouter(zip, "word/footer1.xml", pied);
        } catch (IOException e) {
            throw new IllegalStateException("Création du document Word impossible : " + e.getMessage(), e);
        }
        return out.toByteArray();
    }

    private static void ajouter(ZipOutputStream zip, String nom, String contenu) throws IOException {
        zip.putNextEntry(new ZipEntry(nom));
        zip.write(contenu.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static boolean droite(DocumentMutuelle.Tableau t, int i) {
        return t.adroite() != null && i < t.adroite().length && t.adroite()[i];
    }

    private static void debutTableau(StringBuilder b) {
        b.append("<w:tbl><w:tblPr><w:tblW w:w=\"5000\" w:type=\"pct\"/><w:tblBorders>");
        for (String c : new String[]{"top", "left", "bottom", "right", "insideH", "insideV"}) {
            b.append("<w:").append(c).append(" w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"DDDDDD\"/>");
        }
        b.append("</w:tblBorders><w:tblCellMar><w:left w:w=\"80\" w:type=\"dxa\"/><w:right w:w=\"80\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr>");
    }

    private static void cellule(StringBuilder b, String texte, boolean gras, boolean adroite, String fond) {
        b.append("<w:tc><w:tcPr>");
        if (fond != null) b.append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"").append(fond).append("\"/>");
        b.append("</w:tcPr><w:p><w:pPr><w:spacing w:before=\"40\" w:after=\"40\"/>");
        if (adroite) b.append("<w:jc w:val=\"right\"/>");
        b.append("</w:pPr>").append(run(texte, 18, gras, "000000")).append("</w:p></w:tc>");
    }

    private static void paragraphe(StringBuilder b, String texte, int taille, boolean gras, String couleur, boolean droite, int avant) {
        b.append("<w:p><w:pPr><w:spacing w:before=\"").append(avant).append("\" w:after=\"80\"/>");
        if (droite) b.append("<w:jc w:val=\"right\"/>");
        b.append("</w:pPr>").append(run(texte, taille, gras, couleur)).append("</w:p>");
    }

    private static String run(String texte, int taille, boolean gras, String couleur) {
        return "<w:r><w:rPr><w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:cs=\"Calibri\"/>"
                + (gras ? "<w:b/>" : "") + "<w:color w:val=\"" + couleur + "\"/><w:sz w:val=\"" + taille + "\"/></w:rPr>"
                + "<w:t xml:space=\"preserve\">" + xml(texte) + "</w:t></w:r>";
    }

    private static String xml(String s) {
        if (s == null) return "";
        StringBuilder r = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            switch (c) {
                case '&' -> r.append("&amp;");
                case '<' -> r.append("&lt;");
                case '>' -> r.append("&gt;");
                case '"' -> r.append("&quot;");
                default -> { if (c >= 0x20 || c == '\t' || c == '\n') r.append(c); }
            }
        }
        return r.toString();
    }

    private static String eclaircir(String hex) {
        int v = Integer.parseInt(hex, 16);
        int r = (v >> 16) & 0xFF, g = (v >> 8) & 0xFF, bl = v & 0xFF;
        r = Math.round(r * 0.15f + 255 * 0.85f);
        g = Math.round(g * 0.15f + 255 * 0.85f);
        bl = Math.round(bl * 0.15f + 255 * 0.85f);
        return String.format("%02X%02X%02X", r, g, bl);
    }
}
