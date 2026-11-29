# Real Estate CRM, Voice Notes and Shared Listing Pool Platform (SaaS) — Technical & Product Architecture

This document describes the end-to-end system and phased roadmap for a platform where real-estate agents collect
customer, conversation, project and listing data in one place from the field (mobile and desktop), have their voice
notes transcribed automatically, and — in a multi-tenant SaaS setup — build a shared listing pool with other
real-estate offices.

> **Core principles**
> * The MVP is **Phase 1** only.
> * **Phases 1–5 contain no AI (LLM).** Data is entered through **forms**; voice notes are only transcribed by a
>   speech-to-text engine **running locally on the server** and appended to the description. Scoring, matching and
>   alerts are **rule-based**.
> * AI-assisted extraction and interpretation arrive in **Phase 6** as an **optional add-on**; with it switched off the
>   system is fully functional.
> * The system is multi-tenant (`tenant_id`) from day one and designed to grow into a shared listing pool.
> * Infrastructure is minimal: **PostgreSQL + one backend + one frontend**. No separate queue, cache, search or
>   vector service.

**Developers / agents:** see [CLAUDE.md](CLAUDE.md) for commands and conventions, [docs/adr/](docs/adr/) for
architecture decisions and [docs/deployment.md](docs/deployment.md) for deployment.

### Sample users (development only)

The dev stack (`make up`, then http://localhost:5173) has these accounts. They exist only in the local dev
database; production creates only the operator, from `APP_BOOTSTRAP_PLATFORM_ADMIN_*`.

| Office | Role | E-mail | Password |
|---|---|---|---|
| Platform | Platform operator (manages offices only) | `platform@demo.local` | `platform12345` |
| Demo Emlak | Office admin (sees all customers) | `admin@demo.local` | `admin12345` |
| Demo Emlak | Agent (sees own customers) | `ayse@demo.local` | `ayse12345` |
| Demo Emlak | Agent | `mehmet@demo.local` | `mehmet12345` |
| Güney Gayrimenkul | Office admin (has listings in the shared pool) | `guney@demo.local` | `guney12345` |
| Güney Gayrimenkul | Agent | `kerem@guney.local` | `kerem12345` |

The operator and `admin@demo.local` are created at start-up from `application-dev.yaml`; the others were added
through the app, so `make db-reset` removes them.

---

## 1. Vision and Core Workflows

### 1.1. Customer & Conversation Management (Voice Note + Forms)
* The agent opens a customer card from the mobile (PWA) or web/desktop UI, or searches and selects the customer on the
  quick-note screen (a new-customer form opens if none exists).
* **Voice note:** the agent taps once and speaks. Example: *"Mr. Ahmet called, he is interested in İncek Royal, budget
  around 14 million. We'll talk about the payment plan tomorrow at 15:00."*
* The system:
  1. Transcribes the recording on the server with a local speech-to-text engine.
  2. Appends the text, labelled with date and source, to the customer's **interaction history** and **description**
     (existing content is preserved).
  3. Lets the agent correct the text.
* **Structured fields are entered via forms:** temperature status (`Cold`, `Warm`, `Hot`, `Positive`, `Passive`),
  **heat score 0–100**, budget in TRY (min/max, trade-in/mortgage note), project tags.
* **Follow-up:** the "Call back / schedule" form on the same screen takes a date-time and topic; the system adds a task
  to the **Tomorrow's To-Do / Tasks & Calendar** view.

### 1.2. Project-Based Management & Ready-to-Send Pitch Text
* Projects have categories and detail cards (e.g. *Cuse 1070*, *İncek Royal*, *İncek Zirve*).
* Customer cards show related project tags and a **budget box**.
* **Project page:** location, m², room types, price ranges, payment plans, delivery date and highlights are entered as
  **form fields**. The agent can also describe the project by voice; the description is transcribed and appended to
  the project description.
* A short **template-based** pitch text is generated from the project fields and shared via WhatsApp/SMS with one tap.
* Images are uploaded to the project page and attached to the sharing flow.

### 1.3. Classic Real Estate: Inquiries, Listings and Matching
* Two main flows:
  1. **Inquiries:** what the customer is looking for — region, district/neighbourhood, m², rooms, budget, title-deed /
     usage status, urgency — captured via a form.
  2. **Listings:** properties available for sale/rent, captured via a form.
* Voice notes can be attached to both (transcribed and appended to the description).
* **Matching:** inquiries and listings are scored **rule-based** (0–100) on region, budget tolerance, m², rooms and
  property type; matches are listed and turned into call/pitch actions.

### 1.4. WhatsApp, Contact Import and the Multi-Tenant Shared Pool
* The agent imports their phone contacts (vCard/CSV) to build the customer base.
* WhatsApp chat exports (`.txt/.zip`) are imported and attached to the matching customer's interaction history.
* **SaaS & shared pool model:**
  * The founding office administers the platform; other offices/agents join as tenants.
  * Each office's customer/conversation data stays **isolated**; in the permitted **shared listing / supply-demand
    pool** offices share inventory and matching.
  * Visibility rules: `PRIVATE`, `POOL_MASKED`, `POOL_OPEN`.

---

## 2. Technology Choices

| Layer | Choice | Notes |
|---|---|---|
| Database | **PostgreSQL 18** | Row-level security for tenant isolation, `pg_trgm` for fuzzy search |
| Backend | **Java 25 + Spring Boot 4.1 (Maven)** | Modular monolith, package `tr.com.yavuzduran`; Spring Security (JWT), Spring Data JPA (Hibernate `@TenantId`), Flyway |
| Background jobs | **JobRunr** (on PostgreSQL) | Speech-to-text jobs, scheduled reminders; no separate queue service |
| Speech-to-text | **whisper.cpp** (local, in-process via JNI) | No external service; audio never leaves the server (KVKK) |
| Frontend | **React + Vite + TypeScript (PWA)**, Tailwind v4, shadcn/ui (Radix), TanStack Router + Query, React Hook Form + Zod | Phone-first, Turkish-only UI, light + dark; API types generated from OpenAPI |
| File storage | Server disk volume (can move to S3-compatible storage later) | Audio recordings and images |
| Helper libraries | libphonenumber, Apache POI, OpenCSV, ez-vcard | Phone normalisation, Excel/CSV, vCard |
| Tests | JUnit + Testcontainers | Tenant-isolation tests against real PostgreSQL |
| Deployment | **Coolify** (single Docker Compose stack) | Only the frontend is public; nginx proxies `/api` to the backend |

---

## 3. High-Level System Architecture

```text
+-----------------------------------------------------------------------+
|                    FRONTEND (React PWA, nginx)                        |
|  - Customer card & forms          - Project & listing screens         |
|  - One-tap voice recording        - Tomorrow's to-do / calendar       |
|  - Matching & SaaS admin panel                                        |
+-----------------------------------+-----------------------------------+
                                    | HTTPS / REST (/api, same origin)
                                    v
+-----------------------------------------------------------------------+
|                 BACKEND (Spring Boot, modular monolith)               |
|  Auth / RBAC / tenant context (JWT: tenant_id, user_id, role)         |
|  Modules: customer, interaction, task, project, listing, inquiry,     |
|           matching, importing, tenant, audit                          |
|  Background jobs (JobRunr): speech-to-text (whisper.cpp), reminders   |
+-------------------+-------------------------------+-------------------+
                    |                               |
                    v                               v
+-------------------------------+   +-----------------------------------+
|         POSTGRESQL            |   |          FILE STORAGE             |
| - Relational data + RLS       |   | - Audio recordings                |
| - Job queue tables            |   | - Project / listing images        |
| - pg_trgm fuzzy search        |   |                                   |
+-------------------------------+   +-----------------------------------+

Phase 6 (optional): "ai" module inside the backend -> external LLM API
```

---

## 4. Phased Roadmap

### Phase 1 — MVP (Core CRM, Voice Notes, Heat Score and Calendar)
**Goal:** a working first release that immediately lightens the agent's daily workload: manage customers and
tomorrow's calls in the field with voice notes and forms.

* **Identity & foundation:** login, basic tenant structure, roles (`SUPER_ADMIN`, `TENANT_ADMIN`, `AGENT`).
* **Customer card:** full name, phone, status/temperature, heat score (0–100), budget, project tag and description —
  all editable via forms.
* **Voice note → description:**
  * Record audio or type text from mobile and web.
  * Transcribe locally and append to interaction history + description with date/source labels.
* **Tasks & tomorrow's to-do / calendar:**
  * Create tasks/reminders from the follow-up date-time entered in the form.
  * "Tomorrow's To-Do" list (who, which number, what time, which project/topic).
* **Basic lists & filters:** list and search by temperature, score, project and call date.

### Phase 2 — Project Management, Images and Classic Listings/Inquiries
**Goal:** speed up project sales and bring classic inquiry + listing records together.

* **Project module:**
  * Project cards and category/tag system.
  * Project details via forms; spoken descriptions transcribed and appended to the project description.
  * Template-based pitch/sharing text from project fields (copy / share).
  * Upload, order and attach project images.
* **Classic real estate — inquiries & listings:**
  * Inquiry form (region, budget, m², rooms, usage/title deed, urgency, notes).
  * Listing form with property details/images.
  * Link inquiries and listings to customer cards.

### Phase 3 — Rule-Based Matching, Contact Import and WhatsApp Import
**Goal:** speed up data entry with contact and WhatsApp imports; automate inquiry–listing matching.

* **Matching engine:** criteria-based fit score (0–100) between inquiries and listings, match reasons and a
  suggestion list.
* **Contact import:** bulk import via vCard/CSV, phone normalisation, duplicate detection and merging.
* **WhatsApp import:** import chat exports (`.txt/.zip`), link to customers by phone number and show in the
  interaction history.

### Phase 4 — Multi-Tenant SaaS and Shared Listing Pool
**Goal:** turn the system into a multi-tenant SaaS run by the platform owner, joined by other offices, offering a
shared listing/matching pool.

* **Multi-tenant SaaS administration:** office/team management, user invitations and roles, subscription/quotas (users,
  speech-to-text minutes, storage) and a super-admin panel.
* **Shared pool & visibility:**
  * **Private (`PRIVATE`):** visible only within the office.
  * **Pool — contact masked (`POOL_MASKED`):** details and matches visible; contact data revealed on request/approval.
  * **Pool — open (`POOL_OPEN`):** directly visible in the defined network.
* **Cross-office matching & collaboration:** cross-office match notifications, contact-request flow and
  source/commission notes.

### Phase 5 — Notifications, Analytics and External Ecosystem
**Goal:** proactive (rule-based) reminders, performance analytics and data portability.

* **Notifications:** daily morning summary (today's calls, overdue follow-ups, new matches), alerts for `Hot/Positive`
  customers not contacted for a configurable number of days, push notifications.
* **Analytics & reporting:** demand per project, budget distribution, temperature funnel, agent conversation /
  conversion metrics.
* **External integrations:** Excel/CSV export, audit log.

### Phase 6 — AI Add-on (Optional)
**Goal:** speed up, for offices that want it, the work done with forms and rules in earlier phases. Toggleable per
office; AI output is always a **suggestion/draft** and never written without user approval.

* **Auto-fill forms from conversation notes:** extract customer match, budget, project, temperature and follow-up date
  from the transcript and pre-fill the form.
* **Note summarisation & temperature suggestion:** tidy summary of the description, score/temperature suggestion.
* **AI pitch text:** structured data and persuasive sharing text from a spoken project description.
* **WhatsApp comment agent:** summarise intent, budget/region hints, hesitation/urgency signals from chats into a
  separate "AI comment" field.

---

## 5. Core Data Model (Conceptual)

| Entity | Key fields | Relations |
|---|---|---|
| **Tenant** (office) | `id`, `name`, `plan`, `pool_policy`, `status` | Users, Customers, Projects, Listings, Inquiries |
| **User** | `id`, `tenant_id`, `name`, `email`, `phone`, `role` | Tasks, Interactions |
| **Customer** | `id`, `tenant_id`, `full_name`, `phone`, `temperature` (`COLD`/`WARM`/`HOT`/`POSITIVE`/`PASSIVE`), `heat_score` (0–100), `owner_user_id`, `budget_min`, `budget_max` (TRY), `description`, `last_contact_at` | Interactions, Tasks, Projects, Inquiries |
| **Interaction** (conversation/note) | `id`, `tenant_id`, `customer_id`, `user_id`, `source` (`VOICE`/`TEXT`/`WHATSAPP`), `audio_path`, `transcript`, `transcription_status`, `created_at` | Customer |
| **Task** (calendar) | `id`, `tenant_id`, `user_id`, `customer_id`, `title`, `due_at`, `status` | Customer, User |
| **Project** | `id`, `tenant_id`, `name`, `tag`, `location`, `room_types`, `price_min`, `price_max`, `payment_plan`, `delivery_date`, `description`, `status` | ProjectMedia, Customers |
| **ProjectMedia** | `id`, `tenant_id`, `project_id`, `path`, `caption`, `sort_order` | Project |
| **Inquiry** | `id`, `tenant_id`, `customer_id`, `city`, `district`, `neighborhood`, `budget_min`, `budget_max`, `sqm_min`, `sqm_max`, `rooms`, `sharing_scope` (`PRIVATE`/`POOL_MASKED`/`POOL_OPEN`), `notes` | Customer, Matches |
| **Listing** | `id`, `tenant_id`, `owner_user_id`, `title`, `city`, `district`, `price`, `sqm`, `rooms`, `sharing_scope`, `status` | ListingMedia, Matches |
| **Match** | `id`, `inquiry_id`, `listing_id`, `score` (0–100), `match_reasons`, `status` | Inquiry, Listing |

> In Phase 6 a separate `ai_comment` field and a table for AI suggestions are added to `Customer`; the agent's own
> description and AI output are never stored in the same field.

---

## 6. Voice Processing, Rules and Security

### 6.1. Speech-to-Text Flow (from Phase 1)
```text
Browser recording -> upload -> Interaction (PENDING) -> background job
  -> whisper.cpp (local) -> transcript -> appended to description with date/source label (DONE)
```
* Audio and text never leave the server.
* The existing description is never deleted; new text is appended with date and source labels; the agent can edit it.

### 6.2. Temperature and Scoring
* Label (`Cold`, `Warm`, `Hot`, `Positive`, `Passive`) and numeric score (0–100) are entered by the agent via forms.
* Phase 5 adds rule-based alerts (e.g. a hot customer not contacted for X days).

### 6.3. Data Security, Consent and KVKK
* Audio recordings, contacts and WhatsApp messages are sensitive personal data; access control (RBAC), tenant
  isolation (RLS) and deletion/retention policies apply.
* Sharing data in the pool is based on explicit rules/consent.
* When Phase 6 is enabled, each office explicitly approves which data may be sent to an external AI service.
