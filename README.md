# 🏦 Intelligent E-Banking Platform

<div align="center">

![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.2-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![Spring Cloud](https://img.shields.io/badge/Spring%20Cloud-2025.1.4-6DB33F?style=for-the-badge&logo=spring&logoColor=white)
![Spring AI](https://img.shields.io/badge/Spring%20AI-2.1.1-6DB33F?style=for-the-badge&logo=spring&logoColor=white)
![Apache Kafka](https://img.shields.io/badge/Apache%20Kafka-Streams-231F20?style=for-the-badge&logo=apachekafka&logoColor=white)
![Keycloak](https://img.shields.io/badge/Keycloak-OIDC%20%2F%20OAuth2-4D4D4D?style=for-the-badge&logo=keycloak&logoColor=white)
![Java](https://img.shields.io/badge/Java-21-007396?style=for-the-badge&logo=java&logoColor=white)

**Plateforme E-Banking intelligente en architecture microservices : gestion des comptes & crédits, assistant conversationnel Telegram via MCP, analyse temps réel avec Kafka Streams et sécurité Keycloak OAuth2/OIDC.**

*Author: Soukaina Gourram*

</div>

---

## 📋 Table of Contents

- [Overview](#-overview)
- [Architecture](#-architecture)
- [Microservices](#-microservices)
- [Extension Implémentée](#-extension-implémentée--suivi-des-demandes-via-telegram-mcp)
- [Getting Started](#-getting-started)
- [Comptes de Démonstration](#-comptes-de-démonstration)
- [Scénarios à Tester](#-scénarios-à-tester)
- [API Endpoints](#-api-endpoints)
- [Project Structure](#-project-structure)

---

## 🌟 Overview

**Intelligent E-Banking Platform** est une application bancaire cloud-native reposant sur Spring Boot, Spring Cloud, Spring AI (MCP), Apache Kafka Streams, Keycloak et Angular :

- **Gestion des clients & comptes bancaires** (`customer-service`, `ebank-service`) avec **OpenFeign**, **Resilience4j** et exposition d'outils **MCP** (`STREAMABLE`).
- **Demandes de crédit multi-canaux** (`credit-service`) accessibles depuis **Angular** et depuis le **chatbot Telegram via MCP**, avec association préalable du compte Telegram depuis une session Angular authentifiée.
- **Analyse temps réel des opérations bancaires** (`ebank-service` → topic Kafka `bank-operations` → `analytics-service` avec **Kafka Streams** → tableau de bord Angular actualisé automatiquement).
- **Sécurité centralisée avec Keycloak** (OIDC sur Angular, Resource Server OAuth2/JWT sur `credit-service` et `analytics-service`, contrôle d'accès côté serveur `CLIENT` / `CONSEILLER`).

---

## 🏗️ Architecture

```mermaid
flowchart TB
    subgraph Clients
        ANG["ebank-angular (:4200)\nKeycloak OIDC"]
        TG["Client Telegram\n(Bot Polling / /telegram/simulate)"]
    end

    KC["Keycloak (:8080)\nRealm: ebank-realm\nRoles: CLIENT, CONSEILLER"]
    GW["gateway-service (:8888)\nSpring Cloud Gateway + CORS"]
    EUR["discovery-service (:8761)\nNetflix Eureka"]

    subgraph Services
        CUST["customer-service (:8056)\nH2 + MCP Server"]
        EBANK["ebank-service (:8057)\nH2 + Feign + MCP Server\n+ Kafka Producer"]
        CREDIT["credit-service (:8059)\nH2 + OAuth2/JWT\n+ Telegram Link + MCP Server"]
        BOT["ebank-chatbot (:8058)\nSpring AI + Ollama (llama3.2)\n+ MCP Client"]
        ANA["analytics-service (:8060)\nKafka Streams + OAuth2/JWT"]
    end

    KAFKA[("Apache Kafka (:9092)\nTopic: bank-operations")]

    ANG -- "1. Login OIDC" --> KC
    ANG -- "2. API + Bearer JWT" --> GW
    TG -- "3. /link, /credit, OUI, /mes-demandes" --> BOT

    GW --> CUST
    GW --> EBANK
    GW --> CREDIT
    GW --> ANA

    BOT -- "Vérif code /link (X-Bot-Api-Key)" --> GW
    BOT -- "Appel MCP (streamable-http)\nsubmitCreditRequest / getMyCreditRequests" --> GW
    EBANK -- "Feign + Circuit Breaker" --> CUST
    EBANK -- "Publie BankOperationEvent" --> KAFKA
    KAFKA -- "Fenêtre 5 min par compte" --> ANA

    CUST -.-> EUR
    EBANK -.-> EUR
    CREDIT -.-> EUR
    BOT -.-> EUR
    ANA -.-> EUR
    GW -.-> EUR
```

### Parcours clés

1. **Dépôt depuis Angular (`CHANNEL = ANGULAR`)** :
   - Le client s'authentifie via Keycloak OIDC sur `http://localhost:4200`.
   - Angular envoie `POST /credits` (avec le Bearer JWT) via `gateway-service` (`:8888`) vers `credit-service`.
   - `credit-service` valide le JWT, extrait `preferred_username` et `ROLE_CLIENT`, crée la demande (`CR-...`, statut `EN_ATTENTE`) et retourne la référence.
2. **Dépôt depuis Telegram via MCP (`CHANNEL = TELEGRAM`)** :
   - Depuis Angular (`Mes demandes`), le client authentifié génère un code d'association (`POST /credits/telegram/link-code`).
   - Sur Telegram, il envoie `/link <CODE>` : `ebank-chatbot` vérifie le code auprès de `credit-service` et associe durablement `telegramChatId ↔ clientId`.
   - Avec `/credit`, le chatbot recueille le montant puis la durée, affiche un récapitulatif et attend une confirmation explicite (`OUI` / `CONFIRMER`).
   - Ce n'est qu'après confirmation explicite qu'il appelle l'outil MCP `submitCreditRequest` sur `credit-service` via la Gateway (`http://localhost:8888/credit-service/mcp`). Un abandon (`/annuler` ou `NON`) ne crée aucune demande.
3. **Analyse temps réel avec Kafka Streams** :
   - `POST /accounts/{id}/operations` dans `ebank-service` met à jour le solde, enregistre l'opération et publie un `BankOperationEvent` dans le topic `bank-operations`.
   - `analytics-service` agrège ces événements via **Kafka Streams** par `accountId` et par fenêtre de 5 minutes (`TimeWindows`), puis expose `GET /analytics/operations/summary` (protégé `ROLE_CONSEILLER`).

---

## 🔧 Microservices

| Service | Port | Rôle principal | Base / Stockage | Sécurité |
|---------|------|----------------|-----------------|----------|
| `discovery-service` | `8761` | Serveur Eureka | — | — |
| `gateway-service` | `8888` | API Gateway + CORS (`:4200`) | — | — |
| `customer-service` | `8056` | Gestion clients + Serveur MCP | H2 (`customer-db`) | — |
| `ebank-service` | `8057` | Comptes, opérations, Producteur Kafka + MCP | H2 (`accounts-db`) | — |
| `credit-service` | `8059` | Demandes de crédit, liaison Telegram + MCP | H2 (`credit-db`) | OAuth2/JWT (`CLIENT`, `CONSEILLER`) |
| `analytics-service` | `8060` | Agrégations Kafka Streams par compte/période | State Store RocksDB | OAuth2/JWT (`CONSEILLER`) |
| `ebank-chatbot` | `8058` | Bot Telegram + Spring AI (Ollama) + Client MCP | Mémoire session | `X-Bot-Api-Key` interne |
| `ebank-angular` | `4200` | Interface Client & Conseiller + Dashboard live | — | Keycloak OIDC |

---

## ✨ Extension Implémentée : Suivi des demandes via Telegram (MCP)

Dans `credit-service` ([CreditMcpTools.java](credit-service/src/main/java/net/gourram/creditservice/service/CreditMcpTools.java)), deux outils MCP supplémentaires permettent au client associé de suivre ses demandes depuis le chatbot :
- `getMyCreditRequests(telegramChatId)` → `/mes-demandes` sur Telegram
- `getMyCreditRequestByReference(telegramChatId, reference)` → `/statut CR-...` sur Telegram

Seules les demandes appartenant au `clientId` lié au `telegramChatId` sont accessibles.

---

## 🚀 Getting Started

### Prérequis

- **Java 21+**, **Maven 3.9+**, **Node.js 20+ / npm**, **Docker & Docker Compose**
- **Ollama** avec le modèle `llama3.2` (`ollama pull llama3.2`)
- *(Optionnel)* Un token BotFather Telegram dans `TELEGRAM_BOT_TOKEN` — sans token physique, l'endpoint `POST http://localhost:8058/telegram/simulate` permet d'exécuter exactement le même flux Telegram.

### 1. Démarrer l'infrastructure (Kafka + Keycloak avec le realm `ebank-realm`)

```bash
docker compose up -d
```

- Keycloak : `http://localhost:8080` (console admin : `admin` / `admin`, realm `ebank-realm` importé automatiquement depuis `keycloak/ebank-realm.json`)
- Apache Kafka : `localhost:9092`

### 2. Démarrer les microservices (dans l'ordre)

```bash
# 1. Discovery Service (8761)
cd discovery-service && ./mvnw spring-boot:run

# 2. Customer Service (8056)
cd customer-service && ./mvnw spring-boot:run

# 3. Ebank Service (8057)
cd ebank-service && ./mvnw spring-boot:run

# 4. Credit Service (8059)
cd credit-service && ./mvnw spring-boot:run

# 5. Analytics Service - Kafka Streams (8060)
cd analytics-service && ./mvnw spring-boot:run

# 6. API Gateway (8888)
cd gateway-service && ./mvnw spring-boot:run

# 7. Chatbot & Telegram Service (8058) - attendre que Gateway & Services soient enregistrés
# Optionnel : export TELEGRAM_BOT_TOKEN=<votre_token_botfather>
cd ebank-chatbot && ./mvnw spring-boot:run
```

### 3. Démarrer le frontend Angular (4200)

```bash
cd ebank-angular
npm install
npm start
```

Ouvrir `http://localhost:4200`.

---

## 👤 Comptes de Démonstration

Pré-configurés dans `keycloak/ebank-realm.json` :

| Utilisateur | Mot de passe | Rôle Keycloak | Droits |
|-------------|--------------|---------------|--------|
| `client1` | `1234` | `CLIENT` | Déposer une demande, lier Telegram, consulter ses demandes |
| `client2` | `1234` | `CLIENT` | Tester le refus d'accès (`403`) sur les demandes de `client1` |
| `conseiller1` | `1234` | `CONSEILLER` | Consulter/traiter toutes les demandes + tableau de bord crédits & Kafka Streams |

---

## 🧪 Scénarios à Tester

### Scénario 1 — Dépôt Angular & Dépôt Telegram via MCP (même client `client1`)
1. Se connecter sur `http://localhost:4200` avec `client1` / `1234`.
2. Dans **Mes demandes**, déposer une demande depuis Angular (ex. `50000` DH sur `24` mois), confirmer et noter la référence `CR-...` (`channel = ANGULAR`).
3. Dans l'encart **Associer mon compte Telegram**, cliquer sur **Générer un code d'association** (ex. `A7K9P2QX`).
4. Sur Telegram (ou via `POST http://localhost:8058/telegram/simulate` avec `chatId: "tg-1001"`) :
   - `/link A7K9P2QX` → confirmation d'association à `client1`
   - `/credit` → `80000` → `36` → vérifier le récapitulatif → répondre `NON` ou `/annuler` → vérifier qu'**aucune demande** n'apparaît dans Angular
   - `/credit` → `80000` → `36` → répondre `OUI` → la référence `CR-...` (`channel = TELEGRAM`) est renvoyée et visible dans Angular.

### Scénario 2 — Traitement Conseiller & Tableau de bord
1. Se déconnecter puis se connecter avec `conseiller1` / `1234`.
2. Dans **Demandes à traiter**, retrouver les deux demandes (`ANGULAR` et `TELEGRAM`).
3. Accepter ou refuser la demande `TELEGRAM` en saisissant un motif.
4. Dans **Tableau de bord**, vérifier la mise à jour des compteurs, du délai moyen et le filtre par période.
5. Enregistrer une ou plusieurs opérations (`CREDIT` / `DEBIT`) dans la section **Analyse temps réel des opérations bancaires (Kafka Streams)** et observer l'actualisation automatique par compte et par fenêtre de 5 minutes.

### Scénario 3 — Contrôle d'accès Keycloak (côté serveur)
1. Obtenir un JWT pour `client2` (`1234`) et appeler `GET http://localhost:8888/credits/<REF_DE_CLIENT1>` → `403 Forbidden`.
2. Avec un JWT `client1`, appeler `GET http://localhost:8888/credits`, `PUT http://localhost:8888/credits/<REF>/decision` ou `GET http://localhost:8888/analytics/operations/summary` → `403 Forbidden`.

### Scénario 4 — Extension : Suivi des demandes via Telegram (MCP)
- Envoyer `/mes-demandes` ou `/statut <REF>` sur Telegram : le chatbot interroge `credit-service` via MCP et renvoie le statut actualisé (`ACCEPTEE` / `REFUSEE` + motif).

---

## 📡 API Endpoints

### Via API Gateway (`http://localhost:8888`)

#### Credit Service (OAuth2/JWT)
| Method | URL | Role | Description |
|--------|-----|------|-------------|
| `POST` | `/credits` | `CLIENT` | Déposer une demande (`ANGULAR`) |
| `GET` | `/credits/mine` | `CLIENT` | Lister ses propres demandes |
| `GET` | `/credits` | `CONSEILLER` | Lister toutes les demandes |
| `GET` | `/credits/{reference}` | `CLIENT` / `CONSEILLER` | Consulter une demande (propriétaire ou conseiller) |
| `PUT` | `/credits/{reference}/decision` | `CONSEILLER` | Accepter / refuser avec motif |
| `POST` | `/credits/telegram/link-code` | `CLIENT` | Générer un code d'association Telegram |
| `GET` / `DELETE` | `/credits/telegram/link` | `CLIENT` | Statut ou dissociation Telegram |

#### Ebank & Analytics Services
| Method | URL | Role | Description |
|--------|-----|------|-------------|
| `GET` / `POST` | `/accounts`, `/accounts/{id}` | — | Gestion des comptes bancaires |
| `POST` / `GET` | `/accounts/{id}/operations` | — | Enregistrer (publie sur Kafka) / lister les opérations |
| `GET` | `/analytics/operations/summary` | `CONSEILLER` | KPIs globaux + stats Kafka Streams par compte/période |
| `GET` | `/analytics/operations/accounts/{accountId}` | `CONSEILLER` | Stats Kafka Streams d'un compte |
| `GET` / `POST` | `/customers`, `/customers/{id}` | — | Gestion des clients |

---

## 📁 Project Structure

```
Intelligent-E-Banking-Platform/
├── docker-compose.yml                          # Kafka (KRaft) + Keycloak
├── keycloak/ebank-realm.json                   # Realm, rôles & comptes de démo
├── discovery-service/                          # Eureka Server (:8761)
├── gateway-service/                            # API Gateway + CORS (:8888)
├── customer-service/                           # Clients + MCP Server (:8056)
├── ebank-service/                              # Comptes, opérations, Kafka Producer + MCP (:8057)
├── credit-service/                             # Crédits, OAuth2/JWT, Telegram Link + MCP (:8059)
├── analytics-service/                          # Kafka Streams + OAuth2/JWT (:8060)
├── ebank-chatbot/                              # Spring AI + Ollama + Telegram Bot + MCP Client (:8058)
└── ebank-angular/                              # Frontend Angular + Keycloak OIDC (:4200)
```
