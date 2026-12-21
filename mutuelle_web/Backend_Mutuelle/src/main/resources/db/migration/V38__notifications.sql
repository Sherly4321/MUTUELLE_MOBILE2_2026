-- =====================================================================
-- V38 — Notifications (Bilan réunion §3.12)
-- Une notification vise soit un membre (destinataire_membre_id), soit un
-- poste du bureau (destinataire_role : SG, PR, TR). L'un des deux est
-- obligatoire : contrôlé par NotificationService (MySQL refuse un CHECK sur
-- une colonne utilisée par une clé étrangère avec action référentielle).
-- =====================================================================

CREATE TABLE notifications (
    id                       VARCHAR(36)  NOT NULL,
    destinataire_membre_id   VARCHAR(36)      NULL,
    destinataire_role        VARCHAR(10)      NULL,
    titre                    VARCHAR(255) NOT NULL,
    message                  VARCHAR(1000) NOT NULL,
    lien                     VARCHAR(100)     NULL,
    lu                       BOOLEAN      NOT NULL DEFAULT FALSE,
    date_creation            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_notifications_membre FOREIGN KEY (destinataire_membre_id) REFERENCES membres(id)
        ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_notifications_membre ON notifications (destinataire_membre_id, lu, date_creation);
CREATE INDEX idx_notifications_role ON notifications (destinataire_role, lu, date_creation);
