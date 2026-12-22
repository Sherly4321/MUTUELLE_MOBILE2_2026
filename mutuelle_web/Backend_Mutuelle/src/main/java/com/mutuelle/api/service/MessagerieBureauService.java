package com.mutuelle.api.service;

import com.mutuelle.api.entity.MessageBureau;
import com.mutuelle.api.entity.Poste;
import com.mutuelle.api.repository.MessageBureauRepository;
import com.mutuelle.api.repository.PosteRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Messagerie du bureau (Bilan réunion §3.12) : seuls les titulaires d'un poste
 * (SG, président, trésorier, commissaire) écrivent et lisent.
 */
@Service
public class MessagerieBureauService {

    public static final int LONGUEUR_MAX = 2000;
    private static final int HISTORIQUE = 200;

    @Autowired private MessageBureauRepository messageRepository;
    @Autowired private PosteRepository posteRepository;
    @Autowired private SimulationClock horloge;

    /** Derniers messages, du plus ancien au plus récent ; seulement les nouveaux si « depuis » est fourni. */
    public List<MessageBureau> lister(LocalDateTime depuis) {
        List<MessageBureau> messages;
        if (depuis != null) {
            messages = messageRepository.findByDateEnvoiAfterOrderByDateEnvoiAsc(depuis);
        } else {
            messages = new ArrayList<>(messageRepository.findByOrderByDateEnvoiDesc(PageRequest.of(0, HISTORIQUE)));
            Collections.reverse(messages);
        }
        Map<String, Poste> postes = posteRepository.findAll().stream()
                .collect(Collectors.toMap(Poste::getId, Function.identity()));
        messages.forEach(m -> enrichir(m, postes.get(m.getPosteId())));
        return messages;
    }

    @Transactional
    public MessageBureau envoyer(String posteId, String contenu) {
        if (posteId == null || posteId.isBlank()) {
            throw new IllegalArgumentException("Seuls les membres du bureau peuvent écrire dans cette messagerie.");
        }
        Poste poste = posteRepository.findById(posteId)
                .orElseThrow(() -> new IllegalArgumentException("Seuls les membres du bureau peuvent écrire dans cette messagerie."));
        String texte = contenu == null ? "" : contenu.trim();
        if (texte.isEmpty()) {
            throw new IllegalArgumentException("Le message est vide.");
        }
        if (texte.length() > LONGUEUR_MAX) {
            throw new IllegalArgumentException("Le message dépasse " + LONGUEUR_MAX + " caractères.");
        }
        MessageBureau m = messageRepository.save(MessageBureau.builder()
                .id(UUID.randomUUID().toString())
                .posteId(poste.getId())
                .contenu(texte)
                // À la milliseconde : la base arrondit les nanosecondes, ce qui fausserait « depuis ».
                .dateEnvoi(horloge.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS))
                .build());
        return enrichir(m, poste);
    }

    private MessageBureau enrichir(MessageBureau m, Poste p) {
        if (p != null) {
            m.setAuteurPoste(p.getIntitule() != null ? p.getIntitule().name() : null);
            if (p.getMembre() != null) {
                String prenom = p.getMembre().getPrenom();
                m.setAuteurNom(((prenom != null ? prenom + " " : "") + p.getMembre().getNom()).trim());
            }
        }
        return m;
    }
}
