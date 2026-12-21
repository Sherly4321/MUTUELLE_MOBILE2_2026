package com.mutuelle.api.service;

import com.mutuelle.api.dto.CreateMembreRequest;
import com.mutuelle.api.dto.DemandeAdhesionRequest;
import com.mutuelle.api.entity.DemandeAdhesion;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.StatutAdhesion;
import com.mutuelle.api.repository.DemandeAdhesionRepository;
import com.mutuelle.api.repository.MembreRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Demande d'adhésion en ligne (Bilan réunion §3.11) :
 * le candidat remplit le formulaire public, le secrétaire général valide ou rejette.
 * La validation crée le compte du membre (identifiants aléatoires) et rattache le parrain.
 */
@Service
@Slf4j
public class AdhesionService {

    @Autowired private DemandeAdhesionRepository demandeRepository;
    @Autowired private MembreRepository membreRepository;
    @Autowired private MembreService membreService;
    @Autowired private SimulationClock horloge;
    @Autowired private NotificationService notificationService;

    /** Résultat d'une validation : la demande traitée et le membre créé (avec son mot de passe initial). */
    public record Validation(DemandeAdhesion demande, Membre membre) {
    }

    @Transactional
    public DemandeAdhesion soumettre(DemandeAdhesionRequest request) {
        String couriel = request.getCouriel().trim().toLowerCase();
        String telephone = request.getTelephone().trim();
        if (membreRepository.findByCouriel(couriel).isPresent()) {
            throw new IllegalArgumentException("Un membre utilise déjà cette adresse courriel.");
        }
        if (membreRepository.findByTelephone(telephone).isPresent()) {
            throw new IllegalArgumentException("Un membre utilise déjà ce numéro de téléphone.");
        }
        if (demandeRepository.existsByCourielIgnoreCaseAndStatut(couriel, StatutAdhesion.EN_ATTENTE)
                || demandeRepository.existsByTelephoneAndStatut(telephone, StatutAdhesion.EN_ATTENTE)) {
            throw new IllegalArgumentException("Une demande est déjà en attente pour ce courriel ou ce téléphone.");
        }

        DemandeAdhesion demande = DemandeAdhesion.builder()
                .id(UUID.randomUUID().toString())
                .nom(request.getNom().trim())
                .prenom(request.getPrenom() != null ? request.getPrenom().trim() : null)
                .couriel(couriel)
                .telephone(telephone)
                .message(request.getMessage())
                .parrainId(trouverParrain(request.getParrain()).map(Membre::getId).orElse(null))
                .statut(StatutAdhesion.EN_ATTENTE)
                .dateDemande(horloge.now())
                .build();
        demande = demandeRepository.save(demande);
        log.info("[ADHESION] Nouvelle demande {} ({}).", demande.getId(), couriel);
        notificationService.notifierPoste("SG", "Nouvelle demande d'adhésion",
                nomComplet(demande.getPrenom(), demande.getNom()) + " demande à adhérer à la mutuelle.", "adhesions");
        return enrichir(demande);
    }

    public List<DemandeAdhesion> lister(StatutAdhesion statut) {
        List<DemandeAdhesion> demandes = statut == null
                ? demandeRepository.findAllByOrderByDateDemandeDesc()
                : demandeRepository.findByStatutOrderByDateDemandeDesc(statut);
        demandes.forEach(this::enrichir);
        return demandes;
    }

    public long nombreEnAttente() {
        return demandeRepository.findByStatutOrderByDateDemandeDesc(StatutAdhesion.EN_ATTENTE).size();
    }

    @Transactional
    public Validation valider(String id) {
        DemandeAdhesion demande = enAttente(id);
        Membre membre = membreService.enregistrerMembre(CreateMembreRequest.builder()
                .nom(demande.getNom())
                .prenom(demande.getPrenom())
                .couriel(demande.getCouriel())
                .telephone(demande.getTelephone())
                .parrainId(demande.getParrainId())
                .build());
        demande.setStatut(StatutAdhesion.VALIDEE);
        demande.setMembreId(membre.getId());
        demande.setDateTraitement(horloge.now());
        demandeRepository.save(demande);
        log.info("[ADHESION] Demande {} validée : membre {} créé.", id, membre.getId());
        String nom = nomComplet(demande.getPrenom(), demande.getNom());
        // Information du SG et du nouveau membre après validation (§3.11, §3.12).
        notificationService.notifierPoste("SG", "Adhésion validée",
                "Le compte de " + nom + " a été créé. Transmettez-lui ses identifiants.", "membres");
        notificationService.notifierMembre(membre.getId(), "Bienvenue dans la mutuelle",
                "Votre adhésion a été validée par le secrétaire général. Pensez à changer votre mot de passe depuis votre profil.", null);
        if (demande.getParrainId() != null) {
            notificationService.notifierMembre(demande.getParrainId(), "Votre filleul a rejoint la mutuelle",
                    nom + ", que vous avez parrainé(e), est désormais membre.", null);
        }
        return new Validation(enrichir(demande), membre);
    }

    @Transactional
    public DemandeAdhesion rejeter(String id, String motif) {
        DemandeAdhesion demande = enAttente(id);
        demande.setStatut(StatutAdhesion.REJETEE);
        demande.setMotifRejet(motif != null && !motif.isBlank() ? motif.trim() : null);
        demande.setDateTraitement(horloge.now());
        log.info("[ADHESION] Demande {} rejetée.", id);
        return enrichir(demandeRepository.save(demande));
    }

    private DemandeAdhesion enAttente(String id) {
        DemandeAdhesion demande = demandeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Cette demande d'adhésion n'existe pas."));
        if (demande.getStatut() != StatutAdhesion.EN_ATTENTE) {
            throw new IllegalStateException("Cette demande a déjà été traitée.");
        }
        return demande;
    }

    /** Parrain désigné par son courriel ou son téléphone ; vide si non renseigné. */
    private Optional<Membre> trouverParrain(String contact) {
        if (contact == null || contact.isBlank()) {
            return Optional.empty();
        }
        String c = contact.trim();
        Optional<Membre> parrain = c.contains("@")
                ? membreRepository.findByCouriel(c.toLowerCase())
                : membreRepository.findByTelephone(c.replaceAll("\\s", ""));
        Membre m = parrain.orElseThrow(() -> new IllegalArgumentException(
                "Aucun membre ne correspond au parrain indiqué (courriel ou téléphone)."));
        if (Boolean.FALSE.equals(m.getActif())) {
            throw new IllegalArgumentException("Le parrain indiqué n'est plus actif.");
        }
        return Optional.of(m);
    }

    private static String nomComplet(String prenom, String nom) {
        return ((prenom != null && !prenom.isBlank() ? prenom + " " : "") + nom).trim();
    }

    private DemandeAdhesion enrichir(DemandeAdhesion d) {
        if (d.getParrainId() != null) {
            membreRepository.findById(d.getParrainId()).ifPresent(p ->
                    d.setParrainNom(((p.getPrenom() != null ? p.getPrenom() + " " : "") + p.getNom()).trim()));
        }
        return d;
    }
}
