package com.mutuelle.api.service;

import com.mutuelle.api.dto.EligibilityResponse;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.ParametresGeneraux;
import com.mutuelle.api.repository.MembreRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.text.NumberFormat;
import java.util.*;

/**
 * Assistant de la mutuelle (Bilan réunion §3.13).
 * Fonctionne par règles, sans service externe ni clé : il reconnaît le sujet de la question
 * et répond avec les paramètres en vigueur et, si un membre est indiqué, avec sa situation.
 */
@Service
public class AssistantService {

    public static final int LONGUEUR_MAX = 500;

    public static final List<String> SUGGESTIONS = List.of(
            "Quel est mon solde d'épargne ?",
            "Combien je dois à la mutuelle ?",
            "Comment fonctionne un emprunt ?",
            "Puis-je demander une aide ?",
            "Comment est calculé le renflouement ?",
            "Comment sont répartis les intérêts ?");

    @Autowired private ParametresGenerauxService parametresService;
    @Autowired private MembreRepository membreRepository;
    @Autowired private SortieService sortieService;

    /** Réponse de l'assistant. */
    public record Reponse(String intention, String reponse, List<String> suggestions) {
    }

    private enum Sujet {
        SALUTATION("bonjour", "salut", "bonsoir", "hello", "coucou"),
        MERCI("merci"),
        EPARGNE("epargne", "solde", "economie", "economies", "depot", "deposer", "retrait", "retirer"),
        INTERETS("interet", "interets", "capitalis", "reparti", "repartition"),
        EMPRUNT("emprunt", "emprunter", "pret", "preter", "3 %", "3%", "plafond", "rembourser", "remboursement"),
        PENALITE("penalite", "retard", "15 000", "15000"),
        RENFLOUEMENT("renflouement", "renflouer", "agape", "prime"),
        SOLIDARITE("solidarite", "150 000", "150000"),
        AIDE("aide", "assistance", "maladie", "deces", "naissance", "mariage", "eligible"),
        INACTIVITE("inactif", "inactivite", "caduque", "desactive", "200 000", "200000", "bloque"),
        DETTE("dette", "dois", "devoir", "doit", "situation", "a jour", "retard de paiement"),
        ADHESION("adhesion", "adherer", "inscription", "inscrire", "parrain", "parrainage", "rejoindre", "membre"),
        COMPTE("mot de passe", "connexion", "connecter", "courriel", "email", "e-mail", "profil");

        final String[] mots;

        Sujet(String... mots) {
            this.mots = mots;
        }
    }

    public Reponse repondre(String question, String membreId) {
        String q = normaliser(question);
        if (q.isBlank()) {
            throw new IllegalArgumentException("Posez votre question.");
        }
        if (question.length() > LONGUEUR_MAX) {
            throw new IllegalArgumentException("La question dépasse " + LONGUEUR_MAX + " caractères.");
        }
        Membre membre = membreId == null || membreId.isBlank() ? null : membreRepository.findById(membreId).orElse(null);
        if (membre != null) {
            membre.mettreAJourEtat();
        }
        ParametresGeneraux p = parametresService.getParametres();
        Sujet sujet = detecter(q);
        String texte = sujet == null ? inconnu() : switch (sujet) {
            case SALUTATION -> "Bonjour" + (membre != null && membre.getPrenom() != null ? " " + membre.getPrenom() : "")
                    + " ! Je réponds aux questions sur la mutuelle : épargne, emprunts, solidarité, renflouement, aides, dettes. Que voulez-vous savoir ?";
            case MERCI -> "Avec plaisir ! N'hésitez pas si vous avez une autre question.";
            case EPARGNE -> epargne(membre);
            case INTERETS -> interets(membre);
            case EMPRUNT -> emprunt(p, membre);
            case PENALITE -> penalite(p);
            case RENFLOUEMENT -> renflouement(membre);
            case SOLIDARITE -> solidarite(p, membre);
            case AIDE -> aide(membre);
            case INACTIVITE -> "Une inscription devient caduque (membre inactif) lorsque la dette de solidarité et de renflouement dépasse "
                    + fcfa(Membre.SEUIL_INACTIVITE) + ". Le membre ne peut alors plus se connecter : il doit contacter l'administrateur pour régler ses dettes."
                    + " Un membre qui ne participe plus est désactivé, jamais supprimé.";
            case DETTE -> dettes(membre);
            case ADHESION -> "Pour adhérer, le candidat remplit le formulaire « Demander mon adhésion » (lien sur la page de connexion)."
                    + " Il peut indiquer un parrain (courriel ou téléphone d'un membre). Le secrétaire général valide la demande :"
                    + " le compte est alors créé avec un mot de passe personnel. L'inscription est de " + fcfa(p.getMontantInscription())
                    + " et la solidarité de " + fcfa(p.getMontantSolidarite()) + " est obligatoire ; l'épargne est facultative.";
            case COMPTE -> "Votre identifiant est votre adresse e-mail. Vous pouvez changer votre mot de passe et votre adresse depuis la page Profil."
                    + " Si votre compte est bloqué, contactez le secrétaire général.";
        };
        return new Reponse(sujet == null ? "INCONNU" : sujet.name(), texte, SUGGESTIONS);
    }

    // ----- Réponses -----

    private String epargne(Membre m) {
        String regle = "L'épargne n'est pas obligatoire. Chaque mois, les intérêts payés par les emprunteurs sont répartis entre les épargnants,"
                + " au prorata de leur épargne, et ajoutés à celle-ci.";
        if (m == null) {
            return regle;
        }
        return "Votre épargne est de " + fcfa(m.getEpargne()) + ", dont " + fcfa(m.getInteret()) + " d'intérêts déjà crédités. " + regle;
    }

    private String interets(Membre m) {
        String regle = "Les 3 % retenus sur chaque emprunt sont répartis chaque mois entre les membres qui épargnent, en proportion de leur épargne."
                + " Les intérêts reçus s'ajoutent à l'épargne et comptent pour le mois suivant (intérêts composés)."
                + " Seule la partie entière est créditée ; les fractions restent dans la caisse d'épargne de la mutuelle.";
        return m == null ? regle : regle + " Vous avez reçu " + fcfa(m.getInteret()) + " d'intérêts au total.";
    }

    private String emprunt(ParametresGeneraux p, Membre m) {
        BigDecimal taux = p.getTauxInteretEmprunts() != null ? p.getTauxInteretEmprunts() : new BigDecimal("0.03");
        BigDecimal exemple = new BigDecimal("10000");
        BigDecimal retenu = exemple.multiply(taux).setScale(0, RoundingMode.FLOOR);
        StringBuilder s = new StringBuilder("Lors d'un emprunt, " + pourcent(taux) + " sont retenus tout de suite. Exemple : pour "
                + fcfa(exemple) + ", " + fcfa(retenu) + " sont retenus, vous recevez " + fcfa(exemple.subtract(retenu))
                + " et vous remboursez " + fcfa(exemple) + ". La durée est de " + valeur(p.getDureeMaximaleEmprunt(), 3) + " mois");
        if (p.getFacteurEmprunt() != null) {
            s.append(" et le montant est plafonné à ").append(p.getFacteurEmprunt()).append(" fois votre épargne");
        }
        s.append(". Passé ce délai, une pénalité de ").append(fcfa(p.getMontantPenaliteRetard())).append(" s'ajoute au montant à rembourser.");
        if (m != null) {
            try {
                EligibilityResponse e = sortieService.verifierEligibilitePret(m.getId());
                s.append(e.isEligible()
                        ? " Vous pouvez emprunter" + (e.getMontantMaximum() != null ? " jusqu'à " + fcfa(e.getMontantMaximum()) : "") + "."
                        : " Pour l'instant, vous ne pouvez pas emprunter : " + e.getMessage());
            } catch (RuntimeException ignored) {
                // Pas d'exercice en cours, etc. : la règle générale suffit.
            }
        }
        return s.toString();
    }

    private String penalite(ParametresGeneraux p) {
        return "Un emprunt non remboursé après son échéance reçoit une pénalité de " + fcfa(p.getMontantPenaliteRetard())
                + ", ajoutée au montant à rembourser, puis à nouveau tous les 3 mois tant qu'il n'est pas remboursé."
                + " Il n'y a aucune pénalité sur le renflouement : le membre en retard est seulement privé d'aide.";
    }

    private String renflouement(Membre m) {
        String regle = "À la fin de l'exercice, les dépenses de l'année sont partagées à parts égales entre tous les membres actifs."
                + " Les aides versées (maladie, décès…) sont renflouées dans la caisse de solidarité ;"
                + " l'agapé, la prime du bureau et les autres dépenses de fonctionnement dans la caisse d'inscription."
                + " Tous les membres participent, y compris ceux qui ont reçu une aide ou qui ont déjà une dette. Il n'y a pas de pénalité de retard sur le renflouement.";
        return m == null ? regle : regle + " Il vous reste " + fcfa(m.getDetteRenflouement()) + " de renflouement à payer.";
    }

    private String solidarite(ParametresGeneraux p, Membre m) {
        String regle = "La solidarité de " + fcfa(p.getMontantSolidarite()) + " est obligatoire dès l'inscription."
                + " Elle peut être payée en plusieurs fois et finance les aides aux membres.";
        return m == null ? regle : regle + " Il vous reste " + fcfa(m.getDetteSolidarite()) + " à payer.";
    }

    private String aide(Membre m) {
        String regle = "Pour recevoir une aide, il faut avoir payé toute la solidarité et n'avoir aucune dette de renflouement"
                + " (même 1 FCFA restant entraîne un refus). Les emprunts en cours ne comptent pas.";
        if (m == null) {
            return regle;
        }
        try {
            EligibilityResponse e = sortieService.verifierEligibiliteAide(m.getId());
            return regle + (e.isEligible() ? " Bonne nouvelle : vous pouvez demander une aide." : " Pour l'instant : " + e.getMessage());
        } catch (RuntimeException ex) {
            return regle;
        }
    }

    private String dettes(Membre m) {
        if (m == null) {
            return "Un membre est à jour lorsqu'il n'a aucune dette de solidarité ni de renflouement (les emprunts ne comptent pas)."
                    + " Au-delà de " + fcfa(Membre.SEUIL_INACTIVITE) + " de dette, l'inscription devient caduque.";
        }
        BigDecimal total = valeur(m.getDetteSolidarite()).add(valeur(m.getDetteRenflouement())).add(valeur(m.getDetteInscription()));
        String etat = "a jour".equals(m.getEtat()) ? "Vous êtes à jour." : "Inactif".equals(m.getEtat())
                ? "Votre inscription est caduque : contactez l'administrateur." : "Vous n'êtes pas à jour.";
        return etat + " Solidarité restante : " + fcfa(m.getDetteSolidarite()) + " ; renflouement restant : " + fcfa(m.getDetteRenflouement())
                + (valeur(m.getDetteInscription()).signum() > 0 ? " ; inscription restante : " + fcfa(m.getDetteInscription()) : "")
                + ". Total : " + fcfa(total) + ". Emprunts à rembourser : " + fcfa(m.getDette()) + ".";
    }

    private String inconnu() {
        return "Je n'ai pas compris votre question. Je peux vous renseigner sur l'épargne, les intérêts, les emprunts, les pénalités,"
                + " la solidarité, le renflouement, les aides, vos dettes et l'adhésion. Essayez par exemple : « Combien je dois à la mutuelle ? »";
    }

    // ----- Outils -----

    private static Sujet detecter(String q) {
        Sujet meilleur = null;
        int score = 0;
        for (Sujet s : Sujet.values()) {
            int n = 0;
            for (String mot : s.mots) {
                if (q.contains(mot)) {
                    n += mot.length() > 6 ? 2 : 1;
                }
            }
            // Les formules de politesse ne l'emportent que si rien d'autre n'est demandé.
            if ((s == Sujet.SALUTATION || s == Sujet.MERCI) && n > 0) {
                n = 1;
            }
            if (n > score || (n == score && n > 0 && meilleur != null
                    && (meilleur == Sujet.SALUTATION || meilleur == Sujet.MERCI))) {
                score = n;
                meilleur = s;
            }
        }
        return meilleur;
    }

    static String normaliser(String s) {
        if (s == null) {
            return "";
        }
        String n = Normalizer.normalize(s.toLowerCase(Locale.FRENCH), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replace('\u00a0', ' ').replace('\u202f', ' ').replace('’', '\'').trim();
    }

    private static BigDecimal valeur(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }

    private static int valeur(Integer v, int defaut) {
        return v != null ? v : defaut;
    }

    private static String fcfa(BigDecimal v) {
        NumberFormat f = NumberFormat.getIntegerInstance(Locale.FRANCE);
        return f.format(valeur(v).setScale(0, RoundingMode.HALF_UP)).replace('\u202f', ' ').replace('\u00a0', ' ') + " FCFA";
    }

    private static String pourcent(BigDecimal taux) {
        return taux.multiply(BigDecimal.valueOf(100)).stripTrailingZeros().toPlainString().replace('.', ',') + " %";
    }
}
