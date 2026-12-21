package com.mutuelle.api.service;

import com.mutuelle.api.dto.CreateMembreRequest;
import com.mutuelle.api.dto.UpdateMembreRequest;
import com.mutuelle.api.entity.Membre;
import com.mutuelle.api.entity.ParametresGeneraux;
import com.mutuelle.api.repository.MembreRepository;
import com.mutuelle.api.repository.ParametresGenerauxRepository;
import com.mutuelle.api.repository.PretRepository;
import com.mutuelle.api.repository.SortieRepository;
import com.mutuelle.api.repository.VersementRepository;
import com.mutuelle.api.entity.StatutSortie;
import com.mutuelle.api.entity.StatutVersement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class MembreService {

    private static final Logger log = LoggerFactory.getLogger(MembreService.class);

    @Autowired
    private MembreRepository membreRepository;

    @Autowired
    private PasswordService passwordService;

    @Autowired
    private ParametresGenerauxRepository parametresGenerauxRepository;

    @Autowired
    private PretRepository pretRepository;

    @Autowired
    private VersementRepository versementRepository;

    @Autowired
    private SortieRepository sortieRepository;

    private final SecureRandom secureRandom = new SecureRandom();

    public List<Membre> getAllMembres() {
        return membreRepository.findAll();
    }

    public Optional<Membre> getMembreById(String id) {
        return membreRepository.findById(id);
    }

    public Optional<Membre> loginMembre(String email, String password) {
        Optional<Membre> membreOpt = membreRepository.findByCouriel(email);
        if (membreOpt.isPresent()) {
            Membre membre = membreOpt.get();
            // Un membre inactif ou désactivé est renvoyé aussi : AuthController refuse alors la
            // connexion avec le message « inscription caduque » (Bilan réunion §3.6).
            if (passwordService.matches(password, membre.getMotDePasse())) {
                return Optional.of(membre);
            }
        }
        return Optional.empty();
    }

    public Membre updateMembre(String id, Membre updated) {
        Membre existing = membreRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Membre avec l'id " + id + " n'existe pas"));
        
        existing.setNom(updated.getNom());
        existing.setPrenom(updated.getPrenom());
        existing.setCouriel(updated.getCouriel());
        existing.setTelephone(updated.getTelephone());
        existing.setPhoto(updated.getPhoto());
        
        if (updated.getMotDePasse() != null && !updated.getMotDePasse().trim().isEmpty()) {
            existing.setMotDePasse(passwordService.encode(updated.getMotDePasse()));
        }
        
        return membreRepository.save(existing);
    }

    @Transactional
    public Membre updateMembre(String id, UpdateMembreRequest updated) {
        Membre existing = membreRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Membre avec l'id " + id + " n'existe pas"));

        if (updated.getNom() != null) existing.setNom(updated.getNom());
        if (updated.getPrenom() != null) existing.setPrenom(updated.getPrenom());
        if (updated.getCouriel() != null) {
            membreRepository.findByCouriel(updated.getCouriel()).ifPresent(other -> {
                if (!other.getId().equals(id)) {
                    throw new IllegalArgumentException("Un membre utilise déjà cette adresse courriel");
                }
            });
            existing.setCouriel(updated.getCouriel());
        }
        if (updated.getTelephone() != null) {
            membreRepository.findByTelephone(updated.getTelephone()).ifPresent(other -> {
                if (!other.getId().equals(id)) {
                    throw new IllegalArgumentException("Un membre utilise déjà ce numéro de téléphone");
                }
            });
            existing.setTelephone(updated.getTelephone());
        }
        if (updated.getPhoto() != null) existing.setPhoto(updated.getPhoto());
        if (updated.getMotDePasse() != null && !updated.getMotDePasse().trim().isEmpty()) {
            existing.setMotDePasse(passwordService.encode(updated.getMotDePasse()));
            existing.setCompteVerifie(true);
        }

        return membreRepository.save(existing);
    }

    @Transactional
    public Membre createMembre(Membre membre) {
        if (membre.getMotDePasse() == null || membre.getMotDePasse().trim().isEmpty()) {
            throw new IllegalArgumentException("Le mot de passe est obligatoire pour la création d'un membre");
        }
        membre.setMotDePasse(passwordService.encode(membre.getMotDePasse()));

        if (membre.getDetteInscription() == null) {
            membre.setDetteInscription(java.math.BigDecimal.ZERO);
        }
        if (membre.getDetteSolidarite() == null) {
            membre.setDetteSolidarite(java.math.BigDecimal.ZERO);
        }
        if (membre.getSolidaritePayee() == null) {
            membre.setSolidaritePayee(false);
        }
        membre.setInscriptionPayee(true);
        membre.setActif(true);

        ParametresGeneraux parametres = parametresGenerauxRepository.findBySingletonGuard((byte) 1)
                .orElseThrow(() -> new IllegalStateException("Les paramètres généraux n'ont pas été initialisés"));
        membre.setMontantInscriptionApplique(parametres.getMontantInscription());
        parametres.setCaisseInscriptions(
                parametres.getCaisseInscriptions() == null
                        ? parametres.getMontantInscription()
                        : parametres.getCaisseInscriptions().add(parametres.getMontantInscription()));
        parametresGenerauxRepository.save(parametres);

        return membreRepository.save(membre);
    }

    @Transactional
    public Membre enregistrerMembre(CreateMembreRequest request) {
        if (membreRepository.findByCouriel(request.getCouriel()).isPresent()) {
            throw new IllegalArgumentException("Un membre avec l'adresse courriel " + request.getCouriel() + " existe déjà");
        }
        if (membreRepository.findByTelephone(request.getTelephone()).isPresent()) {
            throw new IllegalArgumentException("Un membre avec le téléphone " + request.getTelephone() + " existe déjà");
        }

        ParametresGeneraux parametres = parametresGenerauxRepository.findBySingletonGuard((byte) 1)
                .orElseThrow(() -> new IllegalStateException("Les paramètres généraux n'ont pas été initialisés"));
        if (parametres.getMontantInscription() == null
                || parametres.getMontantInscription().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Le montant d'inscription configuré est invalide");
        }

        Membre membre = Membre.builder()
                .nom(request.getNom())
                .prenom(request.getPrenom())
                .couriel(request.getCouriel())
                .telephone(request.getTelephone())
                .photo(request.getPhoto())
                .compteVerifie(false)
                .inscriptionPayee(true)
                .actif(true)
                .solidaritePayee(false)
                .detteInscription(BigDecimal.ZERO)
                // La solidarité est obligatoire dès l'inscription (Bilan réunion §3.1).
                .detteSolidarite(parametres.getMontantSolidarite() != null
                        ? parametres.getMontantSolidarite() : BigDecimal.ZERO)
                // Montant d'inscription en vigueur à l'adhésion : un changement ultérieur ne s'applique pas.
                .montantInscriptionApplique(parametres.getMontantInscription())
                .parrainId(parrainValide(request.getParrainId()))
                .build();

        // Mot de passe initial aléatoire, propre à chaque membre ; renvoyé une seule fois au SG.
        String clearPassword = passwordService.genererMotDePasse();
        membre.setMotDePasse(passwordService.encode(clearPassword));

        Membre saved = membreRepository.save(membre);
        saved.setMotDePasseInitial(clearPassword);

        parametres.setCaisseInscriptions(
                parametres.getCaisseInscriptions() == null
                        ? parametres.getMontantInscription()
                        : parametres.getCaisseInscriptions().add(parametres.getMontantInscription()));
        parametresGenerauxRepository.save(parametres);

        log.info("[SG - Enregistrement Membre] Compte créé pour {} : inscription payée de {} FCFA", 
                request.getCouriel(), parametres.getMontantInscription());

        return saved;
    }

    /** Parrain facultatif : doit être un membre existant et actif. */
    private String parrainValide(String parrainId) {
        if (parrainId == null || parrainId.isBlank()) {
            return null;
        }
        Membre parrain = membreRepository.findById(parrainId)
                .orElseThrow(() -> new IllegalArgumentException("Le parrain indiqué n'est pas membre de la mutuelle"));
        if (Boolean.FALSE.equals(parrain.getActif())) {
            throw new IllegalArgumentException("Le parrain indiqué n'est plus actif");
        }
        return parrain.getId();
    }

    @Transactional
    public Membre desactiverMembre(String id) {
        Membre membre = membreRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Membre avec l'id " + id + " n'existe pas"));

        if (Boolean.FALSE.equals(membre.getActif())) {
            throw new IllegalArgumentException("Ce membre est déjà désactivé");
        }

        if (positive(membre.getDette())
                || positive(membre.getDetteInscription())
                || positive(membre.getDetteSolidarite())
                || positive(membre.getDetteRenflouement())
                || pretRepository.existsByMembreIdAndStatut(id, "non rembourse")
                || versementRepository.existsByMembreIdAndStatut(id, StatutVersement.en_attente)
                || sortieRepository.findByMembreId(id).stream()
                        .anyMatch(sortie -> sortie.getStatut() != StatutSortie.recue_par_membre
                                && sortie.getStatut() != StatutSortie.accepte_par_sg_refuse_par_tr
                                && sortie.getStatut() != StatutSortie.refuse_par_sg_accepte_par_tr
                                && sortie.getStatut() != StatutSortie.refuse_par_sg_refuse_par_tr)) {
            throw new IllegalArgumentException("Désactivation refusée : le membre possède des engagements ou demandes financiers ouverts");
        }

        membre.setActif(false);
        membre.setEtat("Inactif");
        Membre saved = membreRepository.save(membre);
        log.info("[NOTIFICATION - MEMBRE] Compte désactivé pour {} (ID: {})", saved.getCouriel(), saved.getId());
        return saved;
    }

    @Transactional
    public Membre reactiverMembre(String id) {
        Membre membre = membreRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Membre avec l'id " + id + " n'existe pas"));
        if (Boolean.TRUE.equals(membre.getActif())) {
            throw new IllegalArgumentException("Ce membre est déjà actif");
        }
        membre.setActif(true);
        membre.mettreAJourEtat();
        Membre saved = membreRepository.save(membre);
        log.info("[NOTIFICATION - MEMBRE] Compte réactivé pour {} (ID: {})", saved.getCouriel(), saved.getId());
        return saved;
    }

    @Transactional
    public Membre demanderChangementCouriel(String id, String nouvelleCouriel) {
        Membre membre = membreRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Membre avec l'id " + id + " n'existe pas"));
        if (nouvelleCouriel.equalsIgnoreCase(membre.getCouriel())) {
            throw new IllegalArgumentException("La nouvelle adresse courriel est identique à l'adresse actuelle");
        }
        if (membreRepository.findByCouriel(nouvelleCouriel).isPresent()
                || (membre.getCourielEnAttente() != null
                        && membreRepository.findByCouriel(nouvelleCouriel).isPresent())) {
            throw new IllegalArgumentException("Cette adresse courriel est déjà utilisée");
        }

        String code = String.format("%06d", secureRandom.nextInt(1_000_000));
        membre.setCourielEnAttente(nouvelleCouriel);
        membre.setCodeConfirmationCouriel(passwordService.encode(code));
        membre.setExpirationConfirmationCouriel(LocalDateTime.now().plusMinutes(15));
        Membre saved = membreRepository.save(membre);
        log.info("[NOTIFICATION - MEMBRE] Code de confirmation d'adresse généré pour {} : {}", nouvelleCouriel, code);
        return saved;
    }

    @Transactional
    public Membre confirmerChangementCouriel(String id, String code) {
        Membre membre = membreRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Membre avec l'id " + id + " n'existe pas"));
        if (membre.getCourielEnAttente() == null
                || membre.getCodeConfirmationCouriel() == null
                || membre.getExpirationConfirmationCouriel() == null) {
            throw new IllegalArgumentException("Aucun changement d'adresse courriel n'est en attente");
        }
        if (membre.getExpirationConfirmationCouriel().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Le code de confirmation a expiré");
        }
        if (!passwordService.matches(code, membre.getCodeConfirmationCouriel())) {
            throw new IllegalArgumentException("Le code de confirmation est invalide");
        }
        String nouvelleCouriel = membre.getCourielEnAttente();
        if (membreRepository.findByCouriel(nouvelleCouriel).isPresent()) {
            throw new IllegalArgumentException("Cette adresse courriel est déjà utilisée");
        }

        membre.setCouriel(nouvelleCouriel);
        membre.setCourielEnAttente(null);
        membre.setCodeConfirmationCouriel(null);
        membre.setExpirationConfirmationCouriel(null);
        Membre saved = membreRepository.save(membre);
        log.info("[NOTIFICATION - MEMBRE] Adresse courriel confirmée pour le membre {}", saved.getId());
        return saved;
    }

    private boolean positive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    public Membre modifierMotDePasse(String id, String nouveauMotDePasse) {
        return modifierMotDePasse(id, nouveauMotDePasse, null);
    }

    public Membre modifierMotDePasse(String id, String nouveauMotDePasse, String ancienMotDePasse) {
        Membre existing = membreRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Membre avec l'id " + id + " n'existe pas"));

        if (nouveauMotDePasse == null || nouveauMotDePasse.trim().isEmpty()) {
            throw new IllegalArgumentException("Le nouveau mot de passe ne peut pas être vide");
        }

        // Compte déjà activé : l'ancien mot de passe est obligatoire
        if (Boolean.TRUE.equals(existing.getCompteVerifie())) {
            if (ancienMotDePasse == null || ancienMotDePasse.isBlank()
                    || !passwordService.matches(ancienMotDePasse, existing.getMotDePasse())) {
                throw new IllegalArgumentException("L'ancien mot de passe est incorrect");
            }
        }

        existing.setMotDePasse(passwordService.encode(nouveauMotDePasse));
        existing.setCompteVerifie(true);
        return membreRepository.save(existing);
    }
}
