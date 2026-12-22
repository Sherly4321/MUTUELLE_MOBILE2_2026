package com.mutuelle.api;

import com.mutuelle.api.service.document.DocumentMutuelle;
import com.mutuelle.api.service.document.DocxRenderer;
import com.mutuelle.api.service.document.PdfRenderer;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Lot 12 : les documents sont de vrais PDF et de vrais fichiers Word. */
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
    @DisplayName("Word : archive .docx avec word/document.xml, texte échappé")
    void docx() throws Exception {
        byte[] docx = DocxRenderer.rendre(exemple());
        boolean document = false;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(docx))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (e.getName().equals("word/document.xml")) {
                    String xml = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                    assertTrue(xml.contains("Épargne &lt;dépôt&gt;"));
                    assertTrue(xml.contains("Nature &amp; co"));
                    document = true;
                }
            }
        }
        assertTrue(document);
    }
}
