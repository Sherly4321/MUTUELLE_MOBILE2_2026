package com.mutuelle.api;

import com.mutuelle.api.service.SuiviAnnuelService;
import com.mutuelle.api.service.document.DocumentMutuelle;
import com.mutuelle.api.service.document.DocumentService;
import com.mutuelle.api.service.document.PdfRenderer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Documents : uniquement des PDF ; bilan des membres calculé selon l'explication de la SG. */
class DocumentsTests {

    private DocumentMutuelle exemple() {
        DocumentMutuelle d = new DocumentMutuelle("Bilan — exercice", "Du 01/01/2027 au 31/12/2027", "bilan");
        d.section("Synthèse").paire("Total des entrées", "150 000 FCFA").paireForte("Résultat", "20 000 FCFA");
        d.section("Opérations").tableau(List.of("Date", "Nature & co", "Montant"),
                List.of(List.of("01/02/2027", "Épargne <dépôt>", "+ 5 000 FCFA")), false, false, true);
        return d;
    }

    @Test
    @DisplayName("PDF : signature %PDF et contenu non vide")
    void pdf() {
        byte[] pdf = PdfRenderer.rendre(exemple());
        assertTrue(pdf.length > 800);
        assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
    }

    @Test
    @DisplayName("PDF paysage avec en-têtes groupés et ligne de totaux")
    void pdfGroupes() {
        DocumentMutuelle d = new DocumentMutuelle("Bilan des membres", null, "bilan-membres");
        d.paysage = true;
        d.section("Membres")
                .groupes(List.of(new DocumentMutuelle.Groupe("", null, null, 1, false),
                        new DocumentMutuelle.Groupe("Fond Solidarité", "montant forfait", "150 000", 2, false),
                        new DocumentMutuelle.Groupe("Inscription et renflouement", "forfait 2025", "42 500", 1, true)))
                .tableau(List.of("Nom", "État", "Dette", "Reste"),
                        List.of(List.of("A", "1", "2", "3"), List.of("Total", "1", "2", "3")), false, true, true, true)
                .avecTotaux();
        byte[] pdf = PdfRenderer.rendre(d);
        assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
    }

    @Test
    @DisplayName("Le format Word n'est plus proposé")
    void pasDeWord() {
        assertEquals(DocumentService.Format.PDF, DocumentService.format("pdf"));
        assertThrows(IllegalArgumentException.class, () -> DocumentService.format("docx"));
    }

    private static BigDecimal bd(long v) { return BigDecimal.valueOf(v); }

    private static SuiviAnnuelService.LigneBilan ligne(boolean nouveau, long sol, long renf, long insc,
                                                       long payeSol, long payeRenf, long payeInsc, long part) {
        return SuiviAnnuelService.ligneBilan("m", "N", "P", "a jour", nouveau, bd(150000), new SuiviAnnuelService.Mouvements(
                bd(sol), bd(renf), bd(insc), bd(payeSol), bd(payeRenf), bd(payeInsc), bd(part)));
    }

    private static void egal(long attendu, BigDecimal v) { assertEquals(0, v.compareTo(bd(attendu)), "attendu " + attendu + ", obtenu " + v); }

    @Test
    @DisplayName("Bilan des membres : ancien membre (dettes solidarité et renflouement)")
    void bilanAncienMembre() {
        var l = ligne(false, 100000, 10000, 5000, 30000, 20000, 0, 42500);
        egal(50000, l.etatDebut());
        egal(100000, l.dette());
        egal(70000, l.detteSolidarite());
        egal(15000, l.detteFinPrecedente());
        egal(37500, l.resteRenflouement());   // 15 000 + 42 500 − 20 000
        egal(107500, l.detteTotale());
    }

    @Test
    @DisplayName("Bilan des membres : un membre à jour ne doit rien")
    void bilanMembreAJour() {
        var l = ligne(true, 0, 0, 0, 0, 0, 0, 0);
        egal(150000, l.etatDebut());
        egal(0, l.dette());
        egal(0, l.detteTotale());
    }

    @Test
    @DisplayName("Bilan des membres : dette supérieure au forfait, versement qui dépasse la Dette")
    void bilanDetteAuDelaDuForfait() {
        var l = ligne(true, 408000, 0, 0, 200000, 0, 0, 0);
        egal(0, l.etatDebut());
        egal(150000, l.dette());
        egal(150000, l.versement());
        egal(0, l.detteSolidarite());
        egal(258000, l.detteFinPrecedente());
        egal(50000, l.etatRenflouement());
        egal(208000, l.detteTotale());        // 408 000 − 200 000
    }

    @Test
    @DisplayName("Bilan des membres : nouveau membre, inscription encore due")
    void bilanNouveauMembre() {
        var l = ligne(true, 150000, 0, 50000, 0, 0, 15000, 0);
        egal(0, l.detteFinPrecedente());
        egal(35000, l.resteRenflouement());   // 50 000 − 15 000
        egal(185000, l.detteTotale());
    }
}
