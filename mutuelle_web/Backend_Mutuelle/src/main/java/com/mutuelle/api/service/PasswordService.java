package com.mutuelle.api.service;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;

@Service
public class PasswordService {

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final SecureRandom random = new SecureRandom();

    // Sans caractères ambigus (0/O, 1/l/I) pour une saisie facile.
    private static final String MAJUSCULES = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String MINUSCULES = "abcdefghijkmnpqrstuvwxyz";
    private static final String CHIFFRES = "23456789";
    private static final String SYMBOLES = "!@#$%&*?";
    private static final int LONGUEUR = 10;

    /**
     * Mot de passe initial aléatoire (Bilan réunion §3.11) : chaque compte créé reçoit le sien.
     * Au moins une majuscule, une minuscule, un chiffre et un symbole.
     */
    public String genererMotDePasse() {
        String tous = MAJUSCULES + MINUSCULES + CHIFFRES + SYMBOLES;
        char[] c = new char[LONGUEUR];
        c[0] = pick(MAJUSCULES);
        c[1] = pick(MINUSCULES);
        c[2] = pick(CHIFFRES);
        c[3] = pick(SYMBOLES);
        for (int i = 4; i < LONGUEUR; i++) {
            c[i] = pick(tous);
        }
        for (int i = LONGUEUR - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            char t = c[i]; c[i] = c[j]; c[j] = t;
        }
        return new String(c);
    }

    private char pick(String alphabet) {
        return alphabet.charAt(random.nextInt(alphabet.length()));
    }

    public String encode(String rawPassword) {
        return passwordEncoder.encode(rawPassword);
    }

    public boolean matches(String rawPassword, String encodedPassword) {
        if (encodedPassword == null) {
            return false;
        }
        // Si le mot de passe stocké est au format BCrypt (commence par $2a$, $2b$ ou $2y$)
        if (encodedPassword.startsWith("$2a$") || encodedPassword.startsWith("$2b$") || encodedPassword.startsWith("$2y$")) {
            return passwordEncoder.matches(rawPassword, encodedPassword);
        }
        // Sinon, comparaison en texte brut pour les données initiales de test/brouillon
        return rawPassword.equals(encodedPassword);
    }
}
