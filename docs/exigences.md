# Exigences du cahier des charges

Pour chaque exigence : où elle est réalisée et ce qui la vérifie. Les classes `…IT` sont des tests
d'intégration (`backend/src/test`) avec de vrais PostgreSQL, Redis, Elasticsearch, stockage S3, serveur
e-mail et agendas CalDAV. Les fichiers `.spec.ts` sont des parcours dans un navigateur (`e2e/`).

## Fonctionnalités (§5)

### Offres et diffusion

| Réf. | Exigence | Réalisation | Vérification |
|---|---|---|---|
| A1 | Offres complètes : compétences, lieu, contrat, salaire, questions, clôture | module `offers`, éditeur d'offre | `OfferIT`, `parcours.spec.ts` |
| A2 | Circuit d'approbation configurable | [validation des offres](validation-offres.md) | `ApprovalIT` |
| A3 | Site carrière : domaine propre, thème, langues, référencement | rendu serveur, certificat à la demande, JSON-LD | `CareerSiteIT`, `parcours.spec.ts` |
| A4 | Flux XML et JSON, API partenaires, provenance | [diffusion](diffusion.md) | `IntegrationsIT` |
| A5 | Clôture automatique, republication, duplication, archivage | tâche quotidienne et actions d'offre | `OfferIT`, `OfferClosingTaskIT` |

### Candidatures et pipeline

| Réf. | Exigence | Réalisation | Vérification |
|---|---|---|---|
| B1 | Candidature rapide, sans compte, avec lien de suivi ; import de profil | formulaire prérempli depuis le CV, portail candidat | `ApplicationIT`, `CvAnalysisIT`, `PortalIT` |
| B2 | Étapes paramétrables et passages automatiques | pipeline par offre (questions réussies, test réussi) | `ApplicationIT`, `AssessmentIT` |
| B3 | Kanban, liste, filtres, tris, actions groupées, raccourcis clavier | espace recruteur, onglet Candidatures | `filter.test.ts`, `parcours.spec.ts` |
| B4 | Doublons et fusion avec historique | [doublons](doublons.md), fusion annulable | `DuplicateIT`, `MergeUndoIT` |
| B5 | Motifs de refus, réponses automatiques, délais suivis | modèles de messages, tableau de bord | `ApplicationIT`, `MessagingIT`, `DashboardIT` |
| B6 | Viviers, étiquettes, listes, relances | module `talent` | `TalentIT` |
| B7 | Notes, mentions, pièces jointes, fil d'activité | module `collaboration` | `CollaborationIT` |

### CV et correspondance

| Réf. | Exigence | Réalisation | Vérification |
|---|---|---|---|
| C1 | Lecture des CV PDF, DOCX et images | Tika et reconnaissance optique | `TextExtractorTest`, `CvParserTest` |
| C2 | Référentiel des compétences et métiers avec synonymes | `resources/referential` | `CvParserTest`, `ScoringModelTest` |
| C3 | Score : éliminatoires, pondérés, expérience, lieu, salaire | [score](score.md) | `ScoringModelTest`, `CvAnalysisIT` |
| C4 | Score expliqué et corrigeable | détail par critère, corrections du recruteur | `ScoringModelTest`, `CvAnalysisIT` |
| C5 | Recherche plein texte et facettes | [recherche](recherche.md), un index par entreprise | `SearchIT`, [charge](../load/README.md) |
| C6 | Critères sensibles exclus, rapport de répartition | [équité](equite.md) | `EquityIT`, `EquityStatisticsTest`, `SensitiveCriteriaTest`, `CvInvarianceTest` |

### Évaluations, entretiens et décisions

| Réf. | Exigence | Réalisation | Vérification |
|---|---|---|---|
| D1 | Créneaux selon les agendas, choix du candidat, confirmation, rappels | module `interviews` | `SlotFinderTest`, `InterviewIT`, `entretien.spec.ts` |
| D2 | Synchronisation CalDAV dans les deux sens, conflits | module `interviews` | `InterviewIT`, `ICalendarsTest` |
| D3 | Visioconférence et fuseaux horaires | salle Jitsi ou lien externe | `InterviewIT` |
| D4 | Grilles d'évaluation, avis masqués jusqu'à sa propre soumission | [évaluations](evaluations.md) | `EvaluationIT` |
| D5 | Tests en ligne : QCM, code, questions ouvertes, minuteur | [tests en ligne](tests-en-ligne.md) | `AssessmentIT`, `GradingTest` |
| D6 | Décision collégiale, lettre d'embauche, signature électronique | [embauche](embauche.md) | `HiringIT` |

### Communication, conformité et pilotage

| Réf. | Exigence | Réalisation | Vérification |
|---|---|---|---|
| E1 | Modèles à variables, e-mails d'un domaine authentifié, historique | module `messaging`, [exploitation](exploitation.md) | `MessagingIT`, `TemplateRendererTest` |
| E2 | Consentement, durée de conservation, purge, export | [conservation](conservation.md) | `PrivacyIT`, `TalentIT` |
| E3 | Journal d'audit non modifiable | chaque consultation, export et décision | `AuthFlowIT`, `PrivacyIT`, `RowLevelSecurityIT` |
| E4 | Entonnoir, délais, sources, coût par embauche, charge | [pilotage](pilotage.md) | `DashboardIT` |
| E5 | Forfaits, facturation récurrente, quotas et alertes | [abonnements](abonnements.md) | `SubscriptionIT`, `BillingRulesTest` |

## Règles de gestion (§6)

| Règle | Vérification |
|---|---|
| Aucune donnée d'une autre entreprise ; partage cabinet-client sur accord | `TenantIsolationIT`, `RowLevelSecurityIT`, `SharingIT` |
| Une seule candidature active par offre, doublons détectés | `ApplicationIT`, `DuplicateIT` |
| Un critère éliminatoire n'écarte qu'après validation du recruteur | `ApplicationIT` |
| Les avis des autres restent cachés tant qu'on n'a pas donné le sien | `EvaluationIT`, `HiringIT` |
| Un créneau n'est confirmé que si les intervenants obligatoires sont libres | `InterviewIT`, `SlotFinderTest` |
| À l'échéance, données effacées et statistiques conservées | `PrivacyIT`, `DashboardIT` |

## Exigences non fonctionnelles (§8)

| Domaine | Réponse | Vérification |
|---|---|---|
| Isolation (base, index, fichiers, caches) | [architecture](architecture.md#isolation-entre-entreprises) | `TenantIsolationIT` (chaque route), `OpenOffersCacheIT` |
| Performance (800 ms, 10 s, 500 en 10 min, 3 000 par minute) | [mesures](../load/README.md) | tests de charge `load/`, `PertinenceIT` |
| Antivirus, liens signés à durée limitée, chiffrement, essais de mots de passe | contrôle à l'envoi, jetons HMAC, AES-256-GCM, limites par adresse | `FileSecurityIT`, `AuthFlowIT`, `SecurityToolsTest` |
| Aucun refus décidé par la machine seule ; modèle versionné | [score](score.md) | `ApplicationIT`, `ScoringModelTest` |
| Accessibilité WCAG 2.1 AA, mobile | pages rendues côté serveur, légères | `accessibilite.spec.ts` (axe), `parcours.spec.ts` (écran de téléphone) |
| Français, arabe (droite à gauche), anglais, fuseaux | i18next et textes des e-mails | `accessibilite.spec.ts`, `i18n.test.ts`, `ICalendarsTest` |

## Critères de recette (§12)

| Critère | Test |
|---|---|
| 500 CV annotés classés en moins de 10 minutes, pertinence atteinte | `PertinenceIT` ([rapport](pertinence)) |
| Aucune requête ne renvoie les données d'une autre entreprise | `TenantIsolationIT`, `RowLevelSecurityIT` |
| Entretien à trois cohérent après modification d'un agenda externe | `InterviewIT` |
| Candidature reçue par deux canaux détectée et fusionnée sans perte | `DuplicateIT` |
| Données purgées à l'échéance, statistiques exactes | `PrivacyIT`, `DashboardIT` |
