package com.mutuelle.api.service;

import com.mutuelle.api.entity.IntitulePoste;
import com.mutuelle.api.entity.ParametresGeneraux;
import com.mutuelle.api.entity.Poste;
import com.mutuelle.api.repository.ParametresGenerauxRepository;
import com.mutuelle.api.repository.PosteRepository;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Thème de la mutuelle (lot 10) : une seule apparence pour tous les comptes,
 * choisie par la secrétaire générale.
 */
@Service
@Slf4j
public class ApparenceService {

    public static final Set<String> PALETTES = Set.of("orange", "orange-vif", "orange-clair", "bleu-vert", "vert", "personnalise");
    private static final Pattern HEX = Pattern.compile("^#[0-9A-Fa-f]{6}$");

    public record Apparence(String palette, String primaire) {}

    @Autowired private ParametresGenerauxService parametresService;
    @Autowired private ParametresGenerauxRepository parametresRepository;
    @Autowired private PosteRepository posteRepository;

    /** Thème courant ; orange par défaut si les paramètres ne sont pas encore créés. */
    public Apparence lire() {
        try {
            ParametresGeneraux p = parametresService.getParametres();
            String palette = p.getThemePalette() != null ? p.getThemePalette() : "orange";
            return new Apparence(palette, "personnalise".equals(palette) ? p.getThemePrimaire() : null);
        } catch (IllegalStateException e) {
            return new Apparence("orange", null);
        }
    }

    /**
     * Change le thème de la mutuelle.
     *
     * @param posteId compte poste qui fait la modification : seul le secrétaire général est autorisé
     */
    @Transactional
    public Apparence modifier(String posteId, String palette, String primaire) {
        Poste poste = posteId == null ? null : posteRepository.findById(posteId).orElse(null);
        if (poste == null || poste.getIntitule() != IntitulePoste.SECRETAIRE_GENERAL) {
            throw new SecurityException("Seule la secrétaire générale peut changer le thème de la mutuelle.");
        }
        if (palette == null || !PALETTES.contains(palette)) {
            throw new IllegalArgumentException("Thème inconnu.");
        }
        String couleur = null;
        if ("personnalise".equals(palette)) {
            if (primaire == null || !HEX.matcher(primaire).matches()) {
                throw new IllegalArgumentException("La couleur doit être au format #RRGGBB.");
            }
            couleur = primaire.toUpperCase();
        }
        ParametresGeneraux p = parametresService.getParametres();
        p.setThemePalette(palette);
        p.setThemePrimaire(couleur);
        parametresRepository.save(p);
        log.info("[APPARENCE] Thème de la mutuelle : {} {}", palette, couleur != null ? couleur : "");
        return new Apparence(palette, couleur);
    }
}
