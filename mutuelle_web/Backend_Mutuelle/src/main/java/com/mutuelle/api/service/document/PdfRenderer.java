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
        Document pdf = new Document(doc.paysage ? PageSize.A4.rotate() : PageSize.A4, doc.paysage ? 28 : 40, doc.paysage ? 28 : 40, 40, 44);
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
                        PdfPTable table = new PdfPTable(s.largeurs != null && s.largeurs.length == tb.entetes().size() ? s.largeurs : largeurs(tb));
                        table.setWidthPercentage(100);
                        boolean[] encadre = new boolean[tb.entetes().size()];
                        boolean[] debut = new boolean[encadre.length];
                        boolean[] fin = new boolean[encadre.length];
                        if (!s.groupes.isEmpty()) {
                            table.setHeaderRows(2);
                            int col = 0;
                            for (DocumentMutuelle.Groupe g : s.groupes) {
                                table.addCell(celluleGroupe(g, principal));
                                for (int k = 0; k < g.colonnes() && col + k < encadre.length; k++) encadre[col + k] = g.encadre();
                                if (g.encadre() && col < encadre.length) debut[col] = true;
                                if (g.encadre() && col + g.colonnes() - 1 < encadre.length) fin[col + g.colonnes() - 1] = true;
                                col += g.colonnes();
                            }
                        } else {
                            table.setHeaderRows(1);
                        }
                        for (int i = 0; i < tb.entetes().size(); i++) {
                            PdfPCell c = cellule(tb.entetes().get(i), gras, droite(tb, i) ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT, fondEntete);
                            c.setVerticalAlignment(Element.ALIGN_MIDDLE);
                            if (encadre[i]) bordsRouges(c, debut[i], fin[i], false);
                            table.addCell(c);
                        }
                        for (int r = 0; r < tb.lignes().size(); r++) {
                            var ligne = tb.lignes().get(r);
                            boolean totaux = s.ligneTotaux && r == tb.lignes().size() - 1;
                            for (int i = 0; i < ligne.size(); i++) {
                                PdfPCell c = cellule(ligne.get(i), totaux ? gras : normal, droite(tb, i) ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT,
                                        totaux ? fondEntete : null);
                                if (i < encadre.length && encadre[i]) bordsRouges(c, debut[i], fin[i], r == tb.lignes().size() - 1);
                                table.addCell(c);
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

    private static final Color ROUGE = new Color(192, 0, 0);
    private static final Color JAUNE = new Color(255, 242, 0);

    private static void rouge(PdfPCell c) {
        c.setBorderColor(ROUGE);
        c.setBorderWidth(1.2f);
    }

    /** Encadré rouge d'un bloc de colonnes : seuls les bords extérieurs du bloc sont rouges. */
    private static void bordsRouges(PdfPCell c, boolean gauche, boolean droite, boolean bas) {
        c.setUseVariableBorders(true);
        if (gauche) { c.setBorderColorLeft(ROUGE); c.setBorderWidthLeft(1.2f); }
        if (droite) { c.setBorderColorRight(ROUGE); c.setBorderWidthRight(1.2f); }
        if (bas) { c.setBorderColorBottom(ROUGE); c.setBorderWidthBottom(1.2f); }
    }

    /** En-tête groupé : libellé en italique, puis détail et montant du forfait surligné en jaune. */
    private static PdfPCell celluleGroupe(DocumentMutuelle.Groupe g, Color principal) {
        Font italique = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 10, Color.BLACK);
        Font detail = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 8.5f, Color.BLACK);
        Font montant = FontFactory.getFont(FontFactory.HELVETICA_BOLDOBLIQUE, 9.5f, Color.BLACK);
        Paragraph p = new Paragraph();
        p.setAlignment(Element.ALIGN_CENTER);
        if (g.libelle() != null && !g.libelle().isBlank()) p.add(new Chunk(g.libelle(), italique));
        if (g.detail() != null || g.montant() != null) {
            p.add(Chunk.NEWLINE);
            if (g.detail() != null) p.add(new Chunk(g.detail() + "  ", detail));
            if (g.montant() != null) {
                Chunk m = new Chunk(" " + g.montant() + " ", montant);
                m.setBackground(JAUNE);
                p.add(m);
            }
        }
        PdfPCell c = new PdfPCell();
        c.addElement(p);
        c.setColspan(Math.max(1, g.colonnes()));
        c.setPadding(3);
        c.setPaddingBottom(5);
        c.setBorderColor(new Color(225, 225, 225));
        if (g.encadre()) rouge(c);
        return c;
    }

    private static Color melange(Color a, Color b, float part) {
        return new Color(
                Math.round(a.getRed() * (1 - part) + b.getRed() * part),
                Math.round(a.getGreen() * (1 - part) + b.getGreen() * part),
                Math.round(a.getBlue() * (1 - part) + b.getBlue() * part));
    }
}
