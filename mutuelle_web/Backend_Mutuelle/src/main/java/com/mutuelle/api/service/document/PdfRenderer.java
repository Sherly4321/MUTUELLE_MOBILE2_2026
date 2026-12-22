package com.mutuelle.api.service.document;

import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Rendu PDF (OpenPDF) d'un {@link DocumentMutuelle} : A4, en-tête, tableaux, numéros de page. */
public final class PdfRenderer {

    private PdfRenderer() {}

    public static byte[] rendre(DocumentMutuelle doc) {
        Color principal = Color.decode(doc.couleur);
        Color fondEntete = melange(principal, Color.WHITE, 0.85f);
        Font titre = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, principal);
        Font sousTitre = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.DARK_GRAY);
        Font h2 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, principal);
        Font normal = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
        Font gras = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.BLACK);
        Font petit = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.GRAY);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document pdf = new Document(PageSize.A4, 40, 40, 48, 48);
        try {
            PdfWriter.getInstance(pdf, out);
            HeaderFooter pied = new HeaderFooter(new Phrase("Mutuelle ENSPY · " + doc.titre + " · page ", petit), true);
            pied.setAlignment(Element.ALIGN_CENTER);
            pied.setBorder(Rectangle.TOP);
            pied.setBorderColor(Color.LIGHT_GRAY);
            pdf.setFooter(pied);
            pdf.addTitle(doc.titre);
            pdf.addCreator("Mutuelle ENSPY");
            pdf.open();

            Paragraph marque = new Paragraph("MUTUELLE ENSPY", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, principal));
            pdf.add(marque);
            Paragraph t = new Paragraph(doc.titre, titre);
            t.setSpacingBefore(4);
            pdf.add(t);
            if (doc.sousTitre != null) pdf.add(new Paragraph(doc.sousTitre, sousTitre));
            pdf.add(new Paragraph("Document généré le "
                    + LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm")), petit));

            for (DocumentMutuelle.Section s : doc.sections) {
                Paragraph h = new Paragraph(s.titre, h2);
                h.setSpacingBefore(14);
                h.setSpacingAfter(6);
                pdf.add(h);
                if (!s.paires.isEmpty()) {
                    PdfPTable tp = new PdfPTable(new float[]{3f, 2f});
                    tp.setWidthPercentage(100);
                    for (DocumentMutuelle.Paire p : s.paires) {
                        tp.addCell(cellule(p.libelle(), p.fort() ? gras : normal, Element.ALIGN_LEFT, null));
                        tp.addCell(cellule(p.valeur(), p.fort() ? gras : normal, Element.ALIGN_RIGHT, null));
                    }
                    pdf.add(tp);
                }
                if (s.tableau != null) {
                    DocumentMutuelle.Tableau tb = s.tableau;
                    if (tb.lignes().isEmpty()) {
                        pdf.add(new Paragraph("Aucune donnée.", petit));
                    } else {
                        PdfPTable table = new PdfPTable(largeurs(tb));
                        table.setWidthPercentage(100);
                        table.setHeaderRows(1);
                        for (int i = 0; i < tb.entetes().size(); i++) {
                            table.addCell(cellule(tb.entetes().get(i), gras, droite(tb, i) ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT, fondEntete));
                        }
                        for (var ligne : tb.lignes()) {
                            for (int i = 0; i < ligne.size(); i++) {
                                table.addCell(cellule(ligne.get(i), normal, droite(tb, i) ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT, null));
                            }
                        }
                        pdf.add(table);
                    }
                }
                if (s.texte != null) {
                    Paragraph p = new Paragraph(s.texte, petit);
                    p.setSpacingBefore(4);
                    pdf.add(p);
                }
            }
            if (doc.piedDePage != null) {
                Paragraph p = new Paragraph(doc.piedDePage, petit);
                p.setSpacingBefore(16);
                pdf.add(p);
            }
        } catch (DocumentException e) {
            throw new IllegalStateException("Création du PDF impossible : " + e.getMessage(), e);
        } finally {
            if (pdf.isOpen()) pdf.close();
        }
        return out.toByteArray();
    }

    /** Largeur de chaque colonne selon la longueur moyenne de son contenu (bornée). */
    private static float[] largeurs(DocumentMutuelle.Tableau t) {
        int n = t.entetes().size();
        float[] l = new float[n];
        for (int i = 0; i < n; i++) {
            float somme = 0;
            for (var ligne : t.lignes()) somme += i < ligne.size() && ligne.get(i) != null ? ligne.get(i).length() : 0;
            float moyenne = t.lignes().isEmpty() ? 0 : somme / t.lignes().size();
            l[i] = Math.max(Math.min(t.entetes().get(i).length(), 14), Math.min(Math.max(moyenne, 6), 40));
        }
        return l;
    }

    private static boolean droite(DocumentMutuelle.Tableau t, int i) {
        return t.adroite() != null && i < t.adroite().length && t.adroite()[i];
    }

    private static PdfPCell cellule(String texte, Font font, int alignement, Color fond) {
        PdfPCell c = new PdfPCell(new Phrase(texte == null ? "" : texte, font));
        c.setHorizontalAlignment(alignement);
        c.setPadding(4);
        c.setBorderColor(new Color(225, 225, 225));
        if (fond != null) c.setBackgroundColor(fond);
        return c;
    }

    private static Color melange(Color a, Color b, float part) {
        return new Color(
                Math.round(a.getRed() * (1 - part) + b.getRed() * part),
                Math.round(a.getGreen() * (1 - part) + b.getGreen() * part),
                Math.round(a.getBlue() * (1 - part) + b.getBlue() * part));
    }
}
