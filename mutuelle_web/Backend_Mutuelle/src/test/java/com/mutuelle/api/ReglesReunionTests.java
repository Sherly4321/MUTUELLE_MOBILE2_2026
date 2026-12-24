package com.mutuelle.api;

import com.mutuelle.api.dto.CreateMembreRequest;
import com.mutuelle.api.dto.EligibilityResponse;
import com.mutuelle.api.entity.*;
import com.mutuelle.api.repository.*;
import com.mutuelle.api.service.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Règles décidées pendant la réunion avec l'enseignante (Bilan des modifications, lot 1) :
 * dépenses de fonctionnement, renflouement ventilé, intérêts mensuels capitalisés,
 * éligibilité à l'aide, recouvrement sur l'épargne, paramètres non rétroactifs,
 * date de fin d'exercice.
 */
@SpringBootTest
class ReglesReunionTests {

    @Autowired private ParametresGenerauxRepository parametresRepository;
    @Autowired private ParametresAideRepository parametresAideRepository;
    @Autowired private MembreRepository membreRepository;
    @Autowired private VersementRepository versementRepository;
    @Autowired private SortieRepository sortieRepository;
    @Autowired private PretRepository pretRepository;
    @Autowired private RemboursementRepository remboursementRepository;
    @Autowired private ExerciceRepository exerciceRepository;
    @Autowired private OperationRepository operationRepository;
    @Autowired private RenflouementRepository renflouementRepository;
    @Autowired private DepenseRepository depenseRepository;
    @Autowired private RepartitionInteretRepository repartitionRepository;

    @Autowired private MembreService membreService;
    @Autowired private VersementService versementService;
    @Autowired private SortieService sortieService;
    @Autowired private ExerciceService exerciceService;
    @Autowired private DepenseService depenseService;
    @Autowired private RenflouementService renflouementService;
    @Autowired private InteretService interetService;
    @Autowired private RecouvrementService recouvrementService;
    @Autowired private ParametresGenerauxService parametresService;
    @Autowired private DettesMembreService dettesMembreService;
    @Autowired private SimulationClock horloge;
    @Autowired private PasswordService passwordService;
    @Autowired private AdhesionService adhesionService;
    @Autowired private DemandeAdhesionRepository demandeAdhesionRepository;
    @Autowired private NotificationService notificationService;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private MessagerieBureauService messagerieBureauService;
    @Autowired private MessageBureauRepository messageBureauRepository;
    @Autowired private PosteRepository posteRepository;
    @Autowired private AssistantService assistantService;
    @Autowired private SuiviAnnuelService suiviAnnuelService;
    @Autowired private ApparenceService apparenceService;
    @Autowired private SessionService sessionService;
    @Autowired private SessionReunionRepository sessionReunionRepository;
    @Autowired private com.mutuelle.api.controller.AuthController authController;

    private int compteur = 0;

    @BeforeEach
    void setUp() {
        nettoyer();
        parametresRepository.save(ParametresGeneraux.builder()
                .montantInscription(new BigDecimal("50000.00"))
                .montantSolidarite(new BigDecimal("150000.00"))
                .tauxInteretEmprunts(new BigDecimal("0.0300"))
                .montantPenaliteRetard(new BigDecimal("15000.00"))
                .facteurEmprunt(5)
                .caisseInscriptions(new BigDecimal("500000.00"))
                .caisseSolidarites(new BigDecimal("500000.00"))
                .caisseEpargnes(new BigDecimal("500000.00"))
                .singletonGuard((byte) 1)
                .build());
        parametresAideRepository.save(ParametresAide.builder().typeAide("maladie").montant(new BigDecimal("100000.00")).build());
    }

    @AfterEach
    void nettoyer() {
        horloge.reset();
        notificationRepository.deleteAll();
        messageBureauRepository.deleteAll();
        posteRepository.deleteAll();
        demandeAdhesionRepository.deleteAll();
        operationRepository.deleteAll();
        sessionReunionRepository.deleteAll();
        renflouementRepository.deleteAll();
        depenseRepository.deleteAll();
        repartitionRepository.deleteAll();
        remboursementRepository.deleteAll();
        pretRepository.deleteAll();
        sortieRepository.deleteAll();
        versementRepository.deleteAll();
        membreRepository.deleteAll();
        parametresRepository.deleteAll();
        parametresAideRepository.deleteAll();
        exerciceRepository.deleteAll();
    }

    /** Membre à jour (solidarité soldée), avec l'épargne donnée. */
    private Membre membreAJour(String epargne) {
        compteur++;
        Membre m = membreService.enregistrerMembre(CreateMembreRequest.builder()
                .nom("Membre" + compteur).prenom("Test")
                .couriel("membre" + compteur + "." + UUID.randomUUID().toString().substring(0, 6) + "@test.cm")
                .telephone("6770000" + String.format("%02d", compteur))
                .build());
        m = membreRepository.findById(m.getId()).orElseThrow();
        m.setDetteSolidarite(BigDecimal.ZERO);
        m.setSolidaritePayee(true);
        m.setEpargne(new BigDecimal(epargne));
        return membreRepository.save(m);
    }

    /** Ligne du bilan de l'exercice en cours, dont la Dette Totale doit égaler les dettes enregistrées. */
    private SuiviAnnuelService.LigneBilan verifierBilan(String membreId) {
        Membre m = membreRepository.findById(membreId).orElseThrow();
        SuiviAnnuelService.LigneBilan l = suiviAnnuelService.bilanMembres(null).lignes().stream()
                .filter(x -> x.membreId().equals(membreId)).findFirst().orElseThrow();
        assertEquals(0, l.detteTotale().compareTo(m.getDetteSolidarite().add(m.getDetteRenflouement()).add(m.getDetteInscription())),
                "Dette Totale : " + l.detteTotale());
        return l;
    }

    private BigDecimal caisse(java.util.function.Function<ParametresGeneraux, BigDecimal> f) {
        return f.apply(parametresService.getParametres());
    }

    /** Aide de 100 000 versée à un membre (enregistre une écriture AIDE sur l'exercice). */
    private void aideVersee(Membre m) {
        Sortie s = sortieService.demanderAide(m.getId(), "maladie");
        sortieService.accepterSg(s.getId());
        sortieService.accepterTr(s.getId());
        sortieService.confirmerMembre(s.getId());
    }

    @Test
    @DisplayName("La solidarité de 150 000 est due dès l'inscription et le montant d'inscription est figé")
    void solidariteDueALInscription() {
        compteur++;
        Membre m = membreService.enregistrerMembre(CreateMembreRequest.builder()
                .nom("Nouveau").prenom("Membre").couriel("nouveau@test.cm").telephone("677999999").build());
        assertEquals(0, m.getDetteSolidarite().compareTo(new BigDecimal("150000.00")));
        assertFalse(m.getSolidaritePayee());
        assertEquals(0, m.getMontantInscriptionApplique().compareTo(new BigDecimal("50000.00")));
    }

    @Test
    @DisplayName("Dépense de fonctionnement : débit de la caisse d'inscription et écriture au journal")
    void depenseDeFonctionnement() {
        membreAJour("0");
        Exercice ex = exerciceService.ouvrirExercice(false).getExercice();
        depenseService.enregistrer(NatureDepense.AGAPE, new BigDecimal("20000"), null);
        depenseService.enregistrer(NatureDepense.PRIME_BUREAU, new BigDecimal("140000"), "Prime annuelle");

        assertEquals(0, caisse(ParametresGeneraux::getCaisseInscriptions).compareTo(new BigDecimal("390000.00")));
        assertEquals(2, depenseService.lister(ex.getId()).size());
        assertEquals(0, operationRepository.totalParTypeEtExercice(TypeOperation.AGAPE, ex.getId()).compareTo(new BigDecimal("20000")));
        assertEquals(0, operationRepository.totalParTypeEtExercice(TypeOperation.DEPENSE_FONCTIONNEMENT, ex.getId()).compareTo(new BigDecimal("140000")));
        assertThrows(IllegalStateException.class,
                () -> depenseService.enregistrer(NatureDepense.AUTRE_FONCTIONNEMENT, new BigDecimal("10000000"), null));
    }

    @Test
    @DisplayName("Renflouement : dépenses ÷ tous les membres actifs, bénéficiaire et membre en retard inclus, paiement ventilé, sans pénalité")
    void renflouementVentile() {
        Membre a = membreAJour("0");
        Membre b = membreAJour("0");
        Membre c = membreAJour("0");
        Membre d = membreAJour("0");
        // Membre non à jour : il contribue aussi ; seul un compte désactivé est exclu
        Membre retard = membreAJour("0");
        retard.setDetteSolidarite(new BigDecimal("10000"));
        retard.setSolidaritePayee(false);
        membreRepository.save(retard);
        Membre desactive = membreAJour("0");
        membreService.desactiverMembre(desactive.getId());

        exerciceService.ouvrirExercice(false);
        aideVersee(a);                                                       // 100 000 d'assistance
        depenseService.enregistrer(NatureDepense.AGAPE, new BigDecimal("60000"), null);
        depenseService.enregistrer(NatureDepense.PRIME_BUREAU, new BigDecimal("140000"), null); // 200 000 de fonctionnement

        RenflouementService.Calcul simu = renflouementService.simuler(exerciceService.requireExerciceEnCours());
        assertEquals(5, simu.getNbMembresAJour());
        assertEquals(0, simu.getPartSolidarite().compareTo(new BigDecimal("20000")));
        assertEquals(0, simu.getPartInscription().compareTo(new BigDecimal("40000")));

        Exercice clos = exerciceService.cloturerExercice();
        assertEquals("ferme", clos.getStatut());

        // Chaque membre actif (bénéficiaire de l'aide et membre en retard compris) doit 60 000
        for (Membre m : List.of(a, b, c, d, retard)) {
            Membre apres = membreRepository.findById(m.getId()).orElseThrow();
            assertEquals(0, apres.getDetteRenflouement().compareTo(new BigDecimal("60000")), apres.getNom());
            assertEquals("non a jour", apres.getEtat());
        }
        assertEquals(0, membreRepository.findById(desactive.getId()).orElseThrow().getDetteRenflouement().compareTo(BigDecimal.ZERO));
        assertEquals(0, dettesMembreService.dettesDuMembre(a.getId()).getDetteRenflouement().compareTo(new BigDecimal("60000")));

        // Une dette de renflouement de 1 FCFA suffit pour refuser l'aide
        EligibilityResponse elig = sortieService.verifierEligibiliteAide(a.getId());
        assertFalse(elig.isEligible());

        // Paiement partiel de 30 000 sur l'exercice suivant : 20 000 → solidarité, 10 000 → inscription
        exerciceService.ouvrirExercice(false);
        BigDecimal solAvant = caisse(ParametresGeneraux::getCaisseSolidarites);
        BigDecimal insAvant = caisse(ParametresGeneraux::getCaisseInscriptions);
        Versement v = versementService.demanderRenflouement(a.getId(), new BigDecimal("30000"));
        versementService.accepterVersement(v.getId());
        assertEquals(0, caisse(ParametresGeneraux::getCaisseSolidarites).subtract(solAvant).compareTo(new BigDecimal("20000")));
        assertEquals(0, caisse(ParametresGeneraux::getCaisseInscriptions).subtract(insAvant).compareTo(new BigDecimal("10000")));
        assertEquals(0, membreRepository.findById(a.getId()).orElseThrow().getDetteRenflouement().compareTo(new BigDecimal("30000")));

        // Pas de dépassement
        assertThrows(IllegalArgumentException.class,
                () -> versementService.demanderRenflouement(a.getId(), new BigDecimal("30001")));

        // Solde : de nouveau éligible à l'aide
        Versement v2 = versementService.demanderRenflouement(a.getId(), new BigDecimal("30000"));
        versementService.accepterVersement(v2.getId());
        assertTrue(sortieService.verifierEligibiliteAide(a.getId()).isEligible());
        assertEquals("a jour", membreRepository.findById(a.getId()).orElseThrow().getEtat());

        // Aucune pénalité n'est jamais inscrite pour un renflouement
        assertEquals(0, operationRepository.totalParType(TypeOperation.PENALITE).compareTo(BigDecimal.ZERO));
    }

    @Test
    @DisplayName("Éligibilité à l'aide : solidarité soldée, prêts et inscription ignorés")
    void eligibiliteAide() {
        Membre m = membreAJour("0");
        m.setDette(new BigDecimal("50000"));           // emprunt en cours : ignoré
        m.setDetteInscription(new BigDecimal("10000")); // ancienne dette d'inscription : ignorée
        m.setInscriptionPayee(false);
        membreRepository.save(m);
        assertTrue(sortieService.verifierEligibiliteAide(m.getId()).isEligible());

        m = membreRepository.findById(m.getId()).orElseThrow();
        m.setDetteSolidarite(new BigDecimal("1"));
        m.setSolidaritePayee(false);
        membreRepository.save(m);
        assertFalse(sortieService.verifierEligibiliteAide(m.getId()).isEligible());
    }

    @Test
    @DisplayName("Intérêts mensuels : prorata, partie entière, reliquat en caisse, capitalisation, pas de double répartition")
    void interetsMensuelsCapitalises() {
        Membre a = membreAJour("10000");
        Membre b = membreAJour("20000");
        Membre c = membreAJour("0"); // n'épargne pas : ne reçoit rien

        interetService.ajouterAReserve(new BigDecimal("1000"));
        RepartitionInteret janvier = interetService.repartir(YearMonth.of(2027, 1)).orElseThrow();
        // 1000 × 10000/30000 = 333,33 → 333 ; 1000 × 20000/30000 = 666,66 → 666 ; reliquat 1
        assertEquals(0, janvier.getDistribue().compareTo(new BigDecimal("999")));
        assertEquals(0, janvier.getReliquat().compareTo(new BigDecimal("1")));
        assertEquals(0, janvier.getDistribue().add(janvier.getReliquat()).compareTo(janvier.getMontant()));

        Membre aJanv = membreRepository.findById(a.getId()).orElseThrow();
        Membre bJanv = membreRepository.findById(b.getId()).orElseThrow();
        assertEquals(0, aJanv.getEpargne().compareTo(new BigDecimal("10333")));   // T + X
        assertEquals(0, bJanv.getEpargne().compareTo(new BigDecimal("20666")));
        assertEquals(0, membreRepository.findById(c.getId()).orElseThrow().getInteret().compareTo(BigDecimal.ZERO));
        assertEquals(0, parametresService.getParametres().getInteretsARepartir().compareTo(BigDecimal.ZERO));

        // Le même mois n'est jamais réparti deux fois
        interetService.ajouterAReserve(new BigDecimal("500"));
        assertTrue(interetService.repartir(YearMonth.of(2027, 1)).isEmpty());

        // Février : base T + X (10333 et 20666, total 30999)
        interetService.repartir(YearMonth.of(2027, 2)).orElseThrow();
        Membre aFev = membreRepository.findById(a.getId()).orElseThrow();
        // 500 × 10333 / 30999 = 166,67 → 166
        assertEquals(0, aFev.getEpargne().compareTo(new BigDecimal("10499")));
        assertEquals(0, aFev.getInteret().compareTo(new BigDecimal("499")));
    }

    @Test
    @DisplayName("Emprunt : le taux appliqué est celui du jour de l'emprunt")
    void tauxNonRetroactif() {
        Membre m = membreAJour("100000");
        exerciceService.ouvrirExercice(false);

        Sortie s = sortieService.demanderPret(m.getId(), new BigDecimal("10000"));
        sortieService.accepterSg(s.getId());
        sortieService.accepterTr(s.getId());
        Pret pret = pretRepository.findByMembreIdAndStatut(m.getId(), "non rembourse").get(0);
        assertEquals(0, pret.getInteretRetenu().compareTo(new BigDecimal("300")));
        assertEquals(0, pret.getMontantRemis().compareTo(new BigDecimal("9700")));
        assertEquals(0, pret.getMontantARembourser().compareTo(new BigDecimal("10000")));

        // Le taux peut changer pendant l'exercice ; le prêt existant garde 3 %
        ParametresGeneraux maj = new ParametresGeneraux();
        maj.setTauxInteretEmprunts(new BigDecimal("0.05"));
        parametresService.updateParametres(maj);
        Pret relu = pretRepository.findById(pret.getId()).orElseThrow();
        assertEquals(0, relu.getTauxInteret().compareTo(new BigDecimal("0.03")));
        assertEquals(0, relu.getInteretRetenu().compareTo(new BigDecimal("300")));

        // Les autres paramètres sont figés pendant l'exercice
        ParametresGeneraux solidarite = new ParametresGeneraux();
        solidarite.setMontantSolidarite(new BigDecimal("200000"));
        assertThrows(IllegalStateException.class, () -> parametresService.updateParametres(solidarite));
    }

    @Test
    @DisplayName("Exercice : pas de clôture avant la date de fin prévue")
    void clotureAvantDateFin() {
        membreAJour("0");
        LocalDateTime debut = LocalDateTime.of(2027, 1, 1, 0, 0);
        LocalDateTime fin = LocalDateTime.of(2027, 12, 31, 23, 59);
        assertThrows(IllegalArgumentException.class, () -> exerciceService.ouvrirExercice(false, fin, debut));

        exerciceService.ouvrirExercice(false, debut, fin);
        horloge.setDateSimulee(LocalDateTime.of(2027, 6, 1, 0, 0));
        assertThrows(IllegalStateException.class, () -> exerciceService.cloturerExercice());

        horloge.setDateSimulee(LocalDateTime.of(2028, 1, 1, 0, 0));
        assertEquals("ferme", exerciceService.cloturerExercice().getStatut());
    }

    @Test
    @DisplayName("Recouvrement : la dette est prélevée sur l'épargne")
    void recouvrementSurEpargne() {
        Membre m = membreAJour("30000");
        m.setDetteSolidarite(new BigDecimal("20000"));
        m.setSolidaritePayee(false);
        m.setDetteRenflouement(BigDecimal.ZERO);
        membreRepository.save(m);
        exerciceService.ouvrirExercice(false);

        BigDecimal solAvant = caisse(ParametresGeneraux::getCaisseSolidarites);
        BigDecimal eparAvant = caisse(ParametresGeneraux::getCaisseEpargnes);
        RecouvrementService.Resultat r = recouvrementService.recouvrerSurEpargne(m.getId());
        assertEquals(0, r.getPreleveSolidarite().compareTo(new BigDecimal("20000")));
        assertEquals(0, r.getEpargneRestante().compareTo(new BigDecimal("10000")));
        assertEquals(0, r.getDetteRestante().compareTo(BigDecimal.ZERO));
        assertEquals(0, caisse(ParametresGeneraux::getCaisseSolidarites).subtract(solAvant).compareTo(new BigDecimal("20000")));
        assertEquals(0, eparAvant.subtract(caisse(ParametresGeneraux::getCaisseEpargnes)).compareTo(new BigDecimal("20000")));
        assertEquals("a jour", membreRepository.findById(m.getId()).orElseThrow().getEtat());

        // Le prélèvement apparaît dans le bilan des membres
        assertEquals(0, verifierBilan(m.getId()).versement().compareTo(new BigDecimal("20000")));

        // Plus rien à recouvrer
        assertThrows(IllegalStateException.class, () -> recouvrementService.recouvrerSurEpargne(m.getId()));
    }

    // ----- Lot 1 : identifiants aléatoires et connexion des membres inactifs (§3.6, §3.11) -----

    @Test
    @DisplayName("Chaque membre créé reçoit un mot de passe aléatoire différent, qui permet de se connecter")
    void motsDePasseAleatoires() {
        Membre a = membreAJour("0");
        Membre b = membreAJour("0");
        Membre creeA = membreRepository.findById(a.getId()).orElseThrow();
        Membre creeB = membreRepository.findById(b.getId()).orElseThrow();
        assertNotEquals(creeA.getMotDePasse(), creeB.getMotDePasse());
        assertFalse(passwordService.matches("MonMot2Passe!", creeA.getMotDePasse()));

        Membre cree = membreService.enregistrerMembre(CreateMembreRequest.builder()
                .nom("Clair").prenom("Mot").couriel("clair@test.cm").telephone("677888777").build());
        String clair = cree.getMotDePasseInitial();
        assertNotNull(clair);
        assertEquals(10, clair.length());
        assertTrue(membreService.loginMembre("clair@test.cm", clair).isPresent());
        for (int i = 0; i < 50; i++) {
            assertNotEquals(passwordService.genererMotDePasse(), passwordService.genererMotDePasse());
        }
    }

    @Test
    @DisplayName("Un membre dont la dette dépasse 200 000 ne peut plus se connecter")
    void inactifNePeutPasSeConnecter() {
        Membre cree = membreService.enregistrerMembre(CreateMembreRequest.builder()
                .nom("Dette").prenom("Lourde").couriel("dette@test.cm").telephone("677555444").build());
        String clair = cree.getMotDePasseInitial();
        Membre m = membreRepository.findById(cree.getId()).orElseThrow();
        m.setDetteSolidarite(new BigDecimal("150000.00"));
        m.setDetteRenflouement(new BigDecimal("55000.00"));
        m.mettreAJourEtat();
        membreRepository.save(m);

        var login = new com.mutuelle.api.dto.LoginRequest();
        login.setLogin("dette@test.cm");
        login.setPassword(clair);
        var reponse = authController.loginMembre(login);
        assertEquals(403, reponse.getStatusCode().value());
        assertTrue(reponse.getBody().getMessage().contains("caduque"));

        // Sous le seuil : connexion acceptée.
        m.setDetteRenflouement(new BigDecimal("50000.00"));
        m.mettreAJourEtat();
        membreRepository.save(m);
        assertEquals(200, authController.loginMembre(login).getStatusCode().value());
    }

    // ----- Lot 2 : demande d'adhésion en ligne, validation par le SG, parrainage (§3.11) -----

    @Test
    @DisplayName("Une demande d'adhésion validée par le SG crée le membre, avec son parrain et un mot de passe propre")
    void adhesionValideeAvecParrain() {
        Membre parrain = membreAJour("0");
        DemandeAdhesion d = adhesionService.soumettre(com.mutuelle.api.dto.DemandeAdhesionRequest.builder()
                .nom("Candidat").prenom("Nouveau").couriel("Candidat@Test.cm").telephone("677123456")
                .parrain(parrain.getCouriel()).build());
        assertEquals(StatutAdhesion.EN_ATTENTE, d.getStatut());
        assertEquals(parrain.getId(), d.getParrainId());
        assertTrue(membreRepository.findByCouriel("candidat@test.cm").isEmpty(),
                "Le candidat ne devient pas membre avant la validation du SG.");

        // Pas de seconde demande en attente pour le même courriel.
        assertThrows(IllegalArgumentException.class, () -> adhesionService.soumettre(
                com.mutuelle.api.dto.DemandeAdhesionRequest.builder()
                        .nom("Doublon").couriel("candidat@test.cm").telephone("677123457").build()));

        AdhesionService.Validation v = adhesionService.valider(d.getId());
        assertNotNull(v.membre().getMotDePasseInitial());
        Membre cree = membreRepository.findByCouriel("candidat@test.cm").orElseThrow();
        assertEquals(parrain.getId(), cree.getParrainId());
        assertEquals(StatutAdhesion.VALIDEE, demandeAdhesionRepository.findById(d.getId()).orElseThrow().getStatut());
        assertTrue(membreService.loginMembre("candidat@test.cm", v.membre().getMotDePasseInitial()).isPresent());

        // Une demande déjà traitée ne peut plus être validée ni rejetée.
        assertThrows(IllegalStateException.class, () -> adhesionService.rejeter(d.getId(), "trop tard"));
    }

    @Test
    @DisplayName("Demande d'adhésion : parrain inconnu refusé, rejet sans création de membre")
    void adhesionRejetee() {
        assertThrows(IllegalArgumentException.class, () -> adhesionService.soumettre(
                com.mutuelle.api.dto.DemandeAdhesionRequest.builder()
                        .nom("X").couriel("x@test.cm").telephone("677000111").parrain("inconnu@test.cm").build()));
        DemandeAdhesion d = adhesionService.soumettre(com.mutuelle.api.dto.DemandeAdhesionRequest.builder()
                .nom("Y").couriel("y@test.cm").telephone("677000112").build());
        DemandeAdhesion r = adhesionService.rejeter(d.getId(), "Dossier incomplet");
        assertEquals(StatutAdhesion.REJETEE, r.getStatut());
        assertEquals("Dossier incomplet", r.getMotifRejet());
        assertTrue(membreRepository.findByCouriel("y@test.cm").isEmpty());
    }

    // ----- Lot 3 : notifications (§3.12) -----

    @Test
    @DisplayName("Notifications : le SG est prévenu d'une demande, le membre et son parrain de la validation")
    void notificationsAdhesion() {
        Membre parrain = membreAJour("0");
        DemandeAdhesion d = adhesionService.soumettre(com.mutuelle.api.dto.DemandeAdhesionRequest.builder()
                .nom("Notif").couriel("notif@test.cm").telephone("677222333").parrain(parrain.getTelephone()).build());
        List<Notification> sg = notificationService.lister(null, "SG");
        assertEquals(1, sg.size());
        assertEquals("adhesions", sg.get(0).getLien());
        assertFalse(sg.get(0).getLu());

        AdhesionService.Validation v = adhesionService.valider(d.getId());
        assertEquals(2, notificationService.lister(null, "SG").size());
        assertEquals(1, notificationService.lister(v.membre().getId(), null).size());
        assertEquals(1, notificationService.lister(parrain.getId(), null).size());

        assertEquals(2, notificationService.toutMarquerLu(null, "sg"));
        assertTrue(notificationService.lister(null, "SG").stream().allMatch(Notification::getLu));
        assertFalse(notificationService.lister(v.membre().getId(), null).get(0).getLu(),
                "Marquer les notifications du SG ne touche pas celles des membres.");
        assertThrows(IllegalArgumentException.class, () -> notificationService.lister(null, null));
    }

    // ----- Lot 4 : messagerie du bureau (§3.12) -----

    @Test
    @DisplayName("Messagerie du bureau : seul un poste écrit, les messages sont lus dans l'ordre")
    void messagerieBureau() {
        Membre titulaire = membreAJour("0");
        Poste sg = posteRepository.save(Poste.builder()
                .intitule(IntitulePoste.SECRETAIRE_GENERAL)
                .login("sg-chat@test.cm").motDePasse("x").membre(titulaire).dateCreation(LocalDateTime.now()).build());

        MessageBureau m1 = messagerieBureauService.envoyer(sg.getId(), "  Réunion samedi à 10 h  ");
        assertEquals("Réunion samedi à 10 h", m1.getContenu());
        assertEquals("SECRETAIRE_GENERAL", m1.getAuteurPoste());
        horloge.setDateSimulee(m1.getDateEnvoi().plusMinutes(1));
        messagerieBureauService.envoyer(sg.getId(), "Ordre du jour : renflouement");

        List<MessageBureau> tous = messagerieBureauService.lister(null);
        assertEquals(2, tous.size());
        assertEquals("Réunion samedi à 10 h", tous.get(0).getContenu());
        assertEquals(1, messagerieBureauService.lister(m1.getDateEnvoi()).size());

        assertThrows(IllegalArgumentException.class, () -> messagerieBureauService.envoyer(null, "intrus"));
        assertThrows(IllegalArgumentException.class, () -> messagerieBureauService.envoyer(sg.getId(), "   "));
    }

    // ----- Lot 6 : assistant (§3.13) -----

    @Test
    @DisplayName("Assistant : reconnaît le sujet et répond avec les paramètres et la situation du membre")
    void assistantParRegles() {
        Membre m = membreAJour("80000");
        m.setDetteRenflouement(new BigDecimal("55000.00"));
        m.mettreAJourEtat();
        membreRepository.save(m);

        var dette = assistantService.repondre("Combien je DOIS à la mutuelle ?", m.getId());
        assertEquals("DETTE", dette.intention());
        assertTrue(dette.reponse().contains("55 000 FCFA"), dette.reponse());

        var emprunt = assistantService.repondre("Comment fonctionne un prêt ?", null);
        assertEquals("EMPRUNT", emprunt.intention());
        assertTrue(emprunt.reponse().contains("9 700 FCFA"), emprunt.reponse());

        var aide = assistantService.repondre("Bonjour, puis-je avoir une aide maladie ?", m.getId());
        assertEquals("AIDE", aide.intention());
        assertTrue(aide.reponse().contains("renflouement"), aide.reponse());

        assertEquals("EPARGNE", assistantService.repondre("quel est mon solde d'épargne", m.getId()).intention());
        assertEquals("INCONNU", assistantService.repondre("quelle heure est-il", null).intention());
        assertThrows(IllegalArgumentException.class, () -> assistantService.repondre("   ", null));
    }

    // ----- Lot 7 : suivi annuel solidarité / renflouement (§3.3) -----

    @Test
    @DisplayName("Suivi annuel : état et dette à X-1, versé et dette à X, pour la solidarité et le renflouement")
    void suiviAnnuel() {
        Membre m1 = membreService.enregistrerMembre(CreateMembreRequest.builder()
                .nom("Suivi").prenom("Sol").couriel("suivi@test.cm").telephone("677444555").build()); // doit 150 000
        Membre a = membreAJour("0");

        horloge.setDateSimulee(LocalDateTime.of(2025, 1, 10, 9, 0));
        exerciceService.ouvrirExercice(false);
        versementService.accepterVersement(versementService.demanderSolidarite(m1.getId(), new BigDecimal("100000")).getId());
        depenseService.enregistrer(NatureDepense.AGAPE, new BigDecimal("200000"), null);
        horloge.setDateSimulee(LocalDateTime.of(2025, 12, 31, 18, 0));
        exerciceService.cloturerExercice();   // deux membres actifs : 100 000 de renflouement chacun

        horloge.setDateSimulee(LocalDateTime.of(2026, 1, 10, 9, 0));
        Exercice x = exerciceService.ouvrirExercice(false).getExercice();
        versementService.accepterVersement(versementService.demanderSolidarite(m1.getId(), new BigDecimal("50000")).getId());
        versementService.accepterVersement(versementService.demanderRenflouement(a.getId(), new BigDecimal("40000")).getId());

        SuiviAnnuelService.Suivi suivi = suiviAnnuelService.suivi(x.getId(), null);
        assertNotNull(suivi.exercicePrecedentId());
        SuiviAnnuelService.Ligne l1 = suivi.lignes().stream().filter(l -> l.membreId().equals(m1.getId())).findFirst().orElseThrow();
        assertEquals(0, l1.solidarite().etatPrecedent().compareTo(new BigDecimal("100000")));
        assertEquals(0, l1.solidarite().dettePrecedente().compareTo(new BigDecimal("50000")));
        assertEquals(0, l1.solidarite().verse().compareTo(new BigDecimal("50000")));
        assertEquals(0, l1.solidarite().dette().compareTo(BigDecimal.ZERO));

        SuiviAnnuelService.Ligne la = suiviAnnuelService.suivi(x.getId(), a.getId()).lignes().get(0);
        assertEquals(0, la.renflouement().dettePrecedente().compareTo(new BigDecimal("100000")));
        assertEquals(0, la.renflouement().verse().compareTo(new BigDecimal("40000")));
        assertEquals(0, la.renflouement().dette().compareTo(new BigDecimal("60000")));
        assertThrows(IllegalArgumentException.class, () -> suiviAnnuelService.suivi("inconnu", null));

        // Bilan des membres : même histoire, et Dette Totale = dettes enregistrées
        SuiviAnnuelService.LigneBilan b1 = verifierBilan(m1.getId());
        assertEquals(0, b1.etatDebut().compareTo(new BigDecimal("100000")));
        assertEquals(0, b1.versement().compareTo(new BigDecimal("50000")));
        assertEquals(0, b1.detteFinPrecedente().compareTo(new BigDecimal("100000")));
        SuiviAnnuelService.LigneBilan ba = verifierBilan(a.getId());
        assertEquals(0, ba.etatRenflouement().compareTo(new BigDecimal("40000")));
        assertEquals(0, ba.detteTotale().compareTo(new BigDecimal("60000")));

        // Exercice précédent : la part de renflouement de l'exercice clôturé est incluse
        SuiviAnnuelService.LigneBilan prec = suiviAnnuelService.bilanMembres(suivi.exercicePrecedentId()).lignes().stream()
                .filter(l -> l.membreId().equals(m1.getId())).findFirst().orElseThrow();
        assertEquals(0, prec.etatDebut().signum());
        assertEquals(0, prec.versement().compareTo(new BigDecimal("100000")));
        assertEquals(0, prec.detteTotale().compareTo(new BigDecimal("150000")));   // 50 000 + part de 100 000
    }

    @Test
    @DisplayName("Lot 9 : demande d'emprunt du membre, refus motivé, décision SG puis trésorier, notifications")
    void demandeEmpruntParLeMembre() {
        Membre m = membreAJour("100000");
        exerciceService.ouvrirExercice(false);

        // Au-delà du plafond (épargne × facteur) : refusée tout de suite, avec la raison.
        IllegalStateException refus = assertThrows(IllegalStateException.class,
                () -> sortieService.demanderPret(m.getId(), new BigDecimal("900000"), "Frais de scolarité", 2));
        assertTrue(refus.getMessage().contains("capacité d'emprunt"), refus.getMessage());
        // Durée hors limite : refusée.
        assertThrows(IllegalArgumentException.class,
                () -> sortieService.demanderPret(m.getId(), new BigDecimal("10000"), "Frais", 99));

        Sortie s = sortieService.demanderPret(m.getId(), new BigDecimal("10000"), "Frais de scolarité", 2);
        assertEquals("Frais de scolarité", s.getMotif());
        assertEquals(2, s.getDureeMois());
        assertFalse(notificationService.lister(null, "SG").isEmpty(), "le SG est prévenu");

        sortieService.accepterSg(s.getId());
        assertTrue(notificationService.lister(null, "TR").stream().anyMatch(n -> n.getTitre().contains("Décaissement")));
        sortieService.accepterTr(s.getId());

        Membre relu = membreRepository.findById(m.getId()).orElseThrow();
        assertEquals(0, relu.getDette().compareTo(new BigDecimal("10000")), "la dette du membre est mise à jour");
        Pret pret = pretRepository.findByMembreIdAndStatut(m.getId(), "non rembourse").get(0);
        assertTrue(pret.getDateEcheance().isBefore(LocalDateTime.now().plusMonths(2).plusDays(1)), "échéance selon la durée choisie");
        List<Notification> recues = notificationService.lister(m.getId(), null);
        assertTrue(recues.stream().anyMatch(n -> n.getTitre().equals("Demande envoyée")));
        assertTrue(recues.stream().anyMatch(n -> n.getTitre().contains("acceptée par le secrétaire")));
        assertTrue(recues.stream().anyMatch(n -> n.getTitre().equals("Emprunt accordé")));

        // Refus par le SG : le membre est notifié.
        Membre autre = membreAJour("100000");
        Sortie s2 = sortieService.demanderPret(autre.getId(), new BigDecimal("5000"));
        sortieService.refuserSg(s2.getId());
        assertTrue(notificationService.lister(autre.getId(), null).stream().anyMatch(n -> n.getTitre().equals("Demande refusée")));
    }

    @Test
    @DisplayName("Lot 10 : seul le SG change le thème de la mutuelle ; couleur contrôlée")
    void themeDeLaMutuelle() {
        assertEquals("orange", apparenceService.lire().palette());
        Membre titulaire = membreAJour("0");
        Poste sg = posteRepository.save(Poste.builder().intitule(IntitulePoste.SECRETAIRE_GENERAL)
                .login("sg-theme@test.cm").motDePasse("x").membre(titulaire).dateCreation(LocalDateTime.now()).build());
        Poste tr = posteRepository.save(Poste.builder().intitule(IntitulePoste.TRESORIER)
                .login("tr-theme@test.cm").motDePasse("x").membre(membreAJour("0")).dateCreation(LocalDateTime.now()).build());

        assertThrows(SecurityException.class, () -> apparenceService.modifier(tr.getId(), "orange-vif", null));
        assertThrows(SecurityException.class, () -> apparenceService.modifier(null, "orange-vif", null));
        assertThrows(IllegalArgumentException.class, () -> apparenceService.modifier(sg.getId(), "rose", null));
        assertThrows(IllegalArgumentException.class, () -> apparenceService.modifier(sg.getId(), "personnalise", "E73E01"));

        apparenceService.modifier(sg.getId(), "orange-vif", null);
        assertEquals("orange-vif", apparenceService.lire().palette());
        apparenceService.modifier(sg.getId(), "personnalise", "#e73e01");
        assertEquals("#E73E01", apparenceService.lire().primaire());
    }

    @Test
    @DisplayName("Lot 11 : sessions mensuelles, clôture automatique à la date de fin avec report des emprunts")
    void sessionsEtClotureAutomatique() {
        Membre m = membreAJour("100000");
        LocalDateTime debut = LocalDateTime.of(2027, 1, 1, 0, 0);
        LocalDateTime fin = LocalDateTime.of(2027, 12, 31, 23, 59, 59);
        horloge.setDateSimulee(debut.plusDays(2));
        assertThrows(IllegalArgumentException.class, () -> exerciceService.ouvrirExerciceParametre(debut, null, 15, 10, null));
        Exercice ex = exerciceService.ouvrirExerciceParametre(debut, fin, 31, 16, "Salle B").getExercice();

        List<SessionReunion> sessions = sessionService.lister(ex.getId());
        assertEquals(12, sessions.size(), "une session par mois");
        assertEquals(28, sessions.get(1).getDateSession().getDayOfMonth(), "février : ramené au dernier jour");
        assertEquals("Salle B", sessions.get(0).getLieu());

        // Une écriture du mois est rattachée à la session de janvier.
        Sortie s = sortieService.demanderPret(m.getId(), new BigDecimal("10000"));
        sortieService.accepterSg(s.getId());
        sortieService.accepterTr(s.getId());
        assertTrue(operationRepository.findAll().stream().anyMatch(o -> sessions.get(0).getId().equals(o.getSessionId())));

        // La SG modifie une session ; une date hors exercice est refusée.
        sessionService.modifier(sessions.get(2).getId(), null, "Domicile du président", null, "TENUE");
        assertThrows(IllegalArgumentException.class,
                () -> sessionService.modifier(sessions.get(2).getId(), LocalDateTime.of(2028, 3, 1, 10, 0), null, null, null));

        // Avant la date de fin : rien ne se passe.
        horloge.setDateSimulee(LocalDateTime.of(2027, 12, 30, 12, 0));
        assertTrue(exerciceService.verifierClotureAutomatique().isEmpty());
        // À la date de fin : clôture automatique, malgré l'emprunt non remboursé (reporté).
        horloge.setDateSimulee(LocalDateTime.of(2028, 1, 1, 0, 5));
        assertEquals("ferme", exerciceService.verifierClotureAutomatique().orElseThrow().getStatut());
        assertEquals(1, pretRepository.findByMembreIdAndStatut(m.getId(), "non rembourse").size(), "emprunt reporté");
        assertTrue(notificationService.lister(null, "SG").stream().anyMatch(n -> n.getTitre().contains("clôturé automatiquement")));
        assertThrows(IllegalStateException.class,
                () -> sessionService.modifier(sessions.get(3).getId(), null, "x", null, null), "historique figé");

        // Le nouvel exercice s'ouvre malgré l'emprunt reporté.
        Exercice suivant = exerciceService.ouvrirExerciceParametre(LocalDateTime.of(2028, 1, 1, 0, 0),
                LocalDateTime.of(2028, 6, 30, 23, 59), 15, 10, null).getExercice();
        assertEquals("en cours", suivant.getStatut());
        assertEquals(6, sessionService.lister(suivant.getId()).size());
    }

    @Test
    @DisplayName("Lot 11 : un exercice sans date de fin reçoit sa date de fin une seule fois, avec ses sessions")
    void parametrerExerciceSansDateDeFin() {
        membreAJour("0");
        horloge.setDateSimulee(LocalDateTime.of(2027, 3, 10, 9, 0));
        Exercice ex = exerciceService.ouvrirExercice(false, LocalDateTime.of(2027, 1, 1, 0, 0), null).getExercice();
        assertThrows(IllegalArgumentException.class,
                () -> exerciceService.parametrerExerciceEnCours(LocalDateTime.of(2027, 2, 1, 0, 0), 5, 10, null), "date passée refusée");
        exerciceService.parametrerExerciceEnCours(LocalDateTime.of(2027, 12, 31, 23, 59), 5, 10, null);
        assertEquals(12, sessionService.lister(ex.getId()).size());
        assertThrows(IllegalStateException.class,
                () -> exerciceService.parametrerExerciceEnCours(LocalDateTime.of(2027, 6, 30, 23, 59), 5, 10, null), "date de fin figée");
    }
}
