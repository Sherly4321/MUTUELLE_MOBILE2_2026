package com.mutuelle.api.service.document;

import java.util.ArrayList;
import java.util.List;

/**
 * Document produit par la mutuelle (lot 12), indépendant du format :
 * rendu en PDF par {@link PdfRenderer}.
 */
public final class DocumentMutuelle {

    /** Paire libellé / valeur (ex. « Total des entrées » / « 150 000 FCFA »). */
    public record Paire(String libelle, String valeur, boolean fort) {}

    /** Tableau : en-têtes, lignes, et colonnes à aligner à droite (montants). */
    public record Tableau(List<String> entetes, List<List<String>> lignes, boolean[] adroite) {}

    /**
     * En-tête groupé au-dessus de plusieurs colonnes (ex. « Fond Solidarité », montant forfait 150 000).
     * {@code montant} est surligné ; {@code encadre} trace le bloc en rouge.
     */
    public record Groupe(String libelle, String detail, String montant, int colonnes, boolean encadre) {}

    /** Section : un titre, puis des paires, un tableau et/ou un texte. */
    public static final class Section {
        public final String titre;
        public final List<Paire> paires = new ArrayList<>();
        public Tableau tableau;
        public String texte;
        /** En-têtes groupés du tableau (facultatif). */
        public List<Groupe> groupes = List.of();
        /** La dernière ligne du tableau est une ligne de totaux (en gras). */
        public boolean ligneTotaux;
        /** Largeurs relatives des colonnes (facultatif ; sinon calculées d'après le contenu). */
        public float[] largeurs;

        public Section(String titre) { this.titre = titre; }

        public Section paire(String libelle, String valeur) { paires.add(new Paire(libelle, valeur, false)); return this; }
        public Section paireForte(String libelle, String valeur) { paires.add(new Paire(libelle, valeur, true)); return this; }
        public Section tableau(List<String> entetes, List<List<String>> lignes, boolean... adroite) {
            this.tableau = new Tableau(entetes, lignes, adroite); return this;
        }
        public Section texte(String t) { this.texte = t; return this; }
        public Section groupes(List<Groupe> g) { this.groupes = g; return this; }
        public Section avecTotaux() { this.ligneTotaux = true; return this; }
        public Section largeurs(float... l) { this.largeurs = l; return this; }
    }

    public final String titre;
    public final String sousTitre;
    public final String nomFichier;
    /** Couleur principale du thème de la mutuelle (#RRGGBB). */
    public String couleur = "#B85A1C";
    public final List<Section> sections = new ArrayList<>();
    public String piedDePage;
    /** Page A4 en paysage (tableaux larges). */
    public boolean paysage;

    public DocumentMutuelle(String titre, String sousTitre, String nomFichier) {
        this.titre = titre;
        this.sousTitre = sousTitre;
        this.nomFichier = nomFichier;
    }

    public Section section(String titre) {
        Section s = new Section(titre);
        sections.add(s);
        return s;
    }
}
