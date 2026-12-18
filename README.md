<div align="center">

# 🤖 AI Mock Interview Platform

**Full-stack AI interview simulator with Resume & Job Description tailoring, Progressive Technical + HR rounds, multi-dimension answer evaluation, and Cloud Firestore persistence.**

![Java](https://img.shields.io/badge/Java-17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.0-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![Spring AI](https://img.shields.io/badge/Spring%20AI-1.0.0--M1-6DB33F?style=for-the-badge&logo=spring&logoColor=white)
![React](https://img.shields.io/badge/React-19-20232A?style=for-the-badge&logo=react&logoColor=61DAFB)
![Vite](https://img.shields.io/badge/Vite-8-646CFF?style=for-the-badge&logo=vite&logoColor=white)
![Tailwind CSS](https://img.shields.io/badge/Tailwind_CSS-3.4-38B2AC?style=for-the-badge&logo=tailwind-css&logoColor=white)
![Firebase](https://img.shields.io/badge/Firebase-Auth_%26_Firestore-FFCA28?style=for-the-badge&logo=firebase&logoColor=black)
![Docker](https://img.shields.io/badge/Docker-Ready-2496ED?style=for-the-badge&logo=docker&logoColor=white)

[Features](#-key-features) • [Architecture](#️-architecture) • [Quick Start](#-quick-start) • [Free AI & Firebase Setup](#-free-ai--firebase-setup) • [API Reference](#-api-reference) • [Free Deployment](#-free-cloud-deployment)

</div>

---

## 🌟 Why This Platform Stands Out

Most mock interview apps only serve generic static questions. **AI Mock Interview** tailors every session to **your resume, your target job description, and your experience level**—combining **Technical + HR rounds**, **Easy → Medium → Hard progression**, **coaching hints**, **sample ideal answers**, and **4-dimension scoring**, while running out-of-the-box locally even without paid API keys.

---

## ✨ Key Features

### 📄 Resume & Job Description Tailoring Studio
- **PDF / TXT / MD Resume Parsing**: Extracts resume text server-side via Apache PDFBox (`POST /api/interviews/parse-resume`) or accepts pasted text.
- **Resume–JD Fit Analyzer**: Computes a **Match Score (0–100%)**, extracts **Matched Skills**, surfaces **JD Skill Gaps**, and highlights recommended focus areas before you start.
- **1-Click Sample Profile**: Test tailoring immediately with a built-in sample Resume & Job Description.

### 🎯 Smart Interview Rounds & Progressive Difficulty
- **Round Modes**: `Technical + HR`, `Mixed (Tech + System Design + HR)`, `Technical Only`, `System Design`, and `HR / Behavioral Only`.
- **Progressive Difficulty (`Easy → Medium → Hard`)**: Automatically sequences prompts from foundational concepts to architectural depth and ownership scenarios.
- **Role-Aware & Tailored Prompts**: Probes both **Resume Deep-Dives** (real project tradeoffs) and **JD Skill Gaps**, with dedicated pools for Python, React/TypeScript, Core Engineering, System Design, and HR/STAR.

### 💬 Live Interview Room & Coaching Tools
- **Question Stepper & Live Timers**: Jump between questions, track answered progress, monitor per-question elapsed time, and view live word counts.
- **Tailored Coaching Hints**: On-demand hints (`GET /api/questions/{id}/hint`) with expected talking points.
- **Sample Ideal Answer Guide**: Toggle a concrete model answer (`GET /api/questions/{id}/sample-answer`) structured with **STAR** (HR) or **4-Step Technical + Metrics** (Technical).
- **4-Dimension Answer Evaluation**: Grades every response on **Overall Score**, **Technical Depth (40%)**, **Communication (30%)**, and **Resume/JD Relevance (30%)**, highlighting matched and missed keywords.

### 📊 Analytics Dashboard & Exportable Reports
- **Real User Analytics**: Tracks total/completed interviews, average & personal-best scores, score progression bars, top verified skills, and recurring JD skill gaps.
- **Question-by-Question Review**: Inspect every question, your response, AI feedback, and collapsible sample ideal answers.
- **Export Anywhere**: Print/Save as **PDF** (`window.print()`) or download a structured **Markdown (`.md`)** report.

### ⚡ Resilient AI & Dual Persistence
- **OpenAI-Compatible AI (Groq Free / OpenAI / OpenRouter / Ollama)**: Works with ultra-fast free Groq (`llama-3.1-8b-instant`) or OpenAI, backed by a `10s` timeout, single-attempt retry protection, `60s` quota-error cooldown, and deterministic Smart Rubric fallback.
- **Cloud Firestore + Local Fallback**: Persists `users`, `interviews`, `questions`, and `answers` in **Cloud Firestore** when Firebase credentials are configured, or falls back transparently to a thread-safe in-memory store for zero-config local runs.

---

## 🏗️ Architecture

```mermaid
flowchart LR
    U["Candidate Browser<br/>React 19 + Vite 8 + Tailwind"] -->|Firebase Auth<br/>Email / Google| FA["Firebase Auth"]
    U -->|REST API + Bearer ID Token| SB["Spring Boot 3.3 API<br/>Java 17"]
    SB -->|Resume PDF / Skill Analysis| RA["ResumeAnalyzerService<br/>Apache PDFBox"]
    SB -->|Question Gen & Evaluation| AI["InterviewAIService<br/>Spring AI + Smart Rubric"]
    AI -->|OpenAI-Compatible REST| LLM["Groq Free / OpenAI / Ollama"]
    SB -->|Batch Writes & Queries| FS["Cloud Firestore<br/>(or In-Memory Fallback)"]
```

---

## 🛠️ Tech Stack

| Layer | Technologies |
|---|---|
| **Frontend** | React `19`, Vite `8`, React Router `6`, Tailwind CSS `3.4`, Axios `1.7`, Firebase Client SDK `10.7` |
| **Backend** | Java `17`, Spring Boot `3.3.0`, Spring AI `1.0.0-M1`, Firebase Admin SDK `9.2.0`, Apache PDFBox `3.0.3`, Lombok |
| **Database & Auth** | Cloud Firestore (NoSQL) + In-Memory Fallback, Firebase Authentication (Google Sign-In & Email/Password) |
| **AI Providers** | Groq (`llama-3.1-8b-instant` / `llama-3.3-70b-versatile`), OpenAI, OpenRouter, Ollama, + Built-in Smart Rubric |
| **Deployment & Testing** | Docker (`eclipse-temurin:17-jre-jammy`), Render, Vercel, JUnit 5, Spring MockMvc, ESLint |

---

## 🚀 Quick Start

### Prerequisites
- **Java 17+** (Maven wrapper `mvnw` / `mvnw.cmd` included)
- **Node.js 18+** & **npm**

### 1. Clone the Repository
```bash
git clone https://github.com/komal-k2005/AI-Mock-Interview.git
cd AI-Mock-Interview
```

### 2. Configure Environment (Optional for Local Demo Mode)
The app works immediately out-of-the-box using **Quick Demo Mode** + **Smart Rubric** + **In-Memory Store**. To enable live AI and Cloud Firestore:
```bash
cp .env.example .env
cp frontend/.env.example frontend/.env
```

### 3. Run the Backend (`http://localhost:8080`)
```bash
cd backend
./mvnw.cmd spring-boot:run   # Windows PowerShell
# ./mvnw spring-boot:run     # macOS / Linux
```

### 4. Run the Frontend (`http://localhost:5173`)
```bash
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173` — sign in with Google/Email (when Firebase is configured) or click **⚡ Quick Demo Mode (Local Dev)** to start immediately.

---

## ⚙️ Free AI & Firebase Setup

### Free Ultra-Fast AI via Groq (< 1s Responses)
1. Create a free API key at [console.groq.com/keys](https://console.groq.com/keys).
2. Update your root `.env` (automatically imported by [application.properties](backend/src/main/resources/application.properties)):
   ```env
   OPENAI_BASE_URL=https://api.groq.com/openai
   OPENAI_MODEL=llama-3.1-8b-instant
   OPENAI_API_KEY=gsk_your_free_groq_key
   AI_TIMEOUT_SECONDS=10
   ```

### Firebase Auth & Cloud Firestore
1. In [Firebase Console](https://console.firebase.google.com/), enable **Authentication** (**Email/Password** & **Google**) and create a **Firestore Database**.
2. Copy your Web App config into `frontend/.env` using `VITE_FIREBASE_*` keys (see [frontend/.env.example](frontend/.env.example)).
3. Generate a **Service Account Private Key** JSON and either:
   - Save it as `backend/src/main/resources/firebase-service-account.json`, **or**
   - Set `GOOGLE_APPLICATION_CREDENTIALS` in `.env` (supports file path, raw JSON, or base64-encoded JSON).

---

## 📚 API Reference

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/auth/register` | Register user (Firebase Admin or local dev fallback) |
| `POST` | `/api/auth/login` | Login in local dev mode / guide Firebase client auth |
| `POST` | `/api/auth/google` | Verify Firebase ID token and upsert user profile |
| `GET` | `/api/auth/verify-email/{email}` | Check email verification status |
| `POST` | `/api/interviews/parse-resume` | Extract text & skills from uploaded `.pdf`, `.txt`, `.md` |
| `POST` | `/api/interviews/analyze-profile` | Compute Resume–JD fit score, matched skills & skill gaps |
| `POST` | `/api/interviews` | Create tailored interview & batch-generate questions |
| `GET` | `/api/interviews` | List interviews for the active user |
| `GET` | `/api/interviews/{id}` | Get full interview report, questions, and answers |
| `GET` | `/api/interviews/{id}/questions` | Get questions, saved answers, and AI/DB status |
| `POST` | `/api/interviews/{id}/complete` | Finalize interview summary, strengths & growth areas |
| `DELETE` | `/api/interviews/{id}` | Delete interview and associated questions/answers |
| `POST` | `/api/questions/{id}/answer` | Evaluate & save answer with 4-dimension score |
| `GET` | `/api/questions/{id}/hint` | Get tailored coaching hint & expected points |
| `GET` | `/api/questions/{id}/sample-answer` | Get model answer (`STAR` or `Technical + Metrics`) |
| `GET` | `/api/dashboard` | Get aggregated analytics, score trend & skill insights |

---

## 🌐 Free Cloud Deployment

| Component | Recommended Free Tier | Root Directory |
|---|---|---|
| **Frontend** | **Vercel** (Hobby Plan, SPA rewrite via [frontend/vercel.json](frontend/vercel.json)) | `frontend` |
| **Backend** | **Render** (Free Docker Web Service via [backend/Dockerfile](backend/Dockerfile) on `eclipse-temurin:17-jre-jammy`) | `backend` |
| **Database & Auth** | **Firebase Spark Plan** (Auth + Cloud Firestore) | — |
| **AI Inference** | **Groq Free Tier** (`llama-3.1-8b-instant`) | — |

### Deployment Checklist
1. **Render (Backend)**: Set `PORT=8080`, `OPENAI_BASE_URL=https://api.groq.com/openai`, `OPENAI_MODEL=llama-3.1-8b-instant`, `OPENAI_API_KEY`, `GOOGLE_APPLICATION_CREDENTIALS` (base64 service account JSON), and `FRONTEND_URL` (your Vercel URL).
2. **Vercel (Frontend)**: Set `VITE_API_URL` (your Render URL, no trailing `/`) and all `VITE_FIREBASE_*` variables.
3. **Firebase Console**: Add your Vercel domain (`your-app.vercel.app`) under **Authentication → Settings → Authorized domains**.

---

## 🧪 Verification & Testing

### Backend (JUnit 5 + Spring MockMvc)
```bash
cd backend
./mvnw.cmd test   # or ./mvnw test
```
Covers resume PDF/text skill extraction ([ResumeAnalyzerServiceTest](backend/src/test/java/com/mockinterview/backend/ResumeAnalyzerServiceTest.java)) and the full interview lifecycle including `Technical + HR` progressive difficulty and sample answers ([InterviewFlowIntegrationTest](backend/src/test/java/com/mockinterview/backend/InterviewFlowIntegrationTest.java)).

### Frontend (ESLint + Vite Production Build)
```bash
cd frontend
npm run lint
npm run build
```

---

## 📂 Project Structure

```text
AI-Mock-Interview/
├── .env.example
├── README.md
├── backend/
│   ├── Dockerfile                 # Multi-stage Maven + Jammy JRE (glibc for Firestore gRPC)
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/mockinterview/backend/
│       │   ├── config/            # CorsConfig, FirebaseConfig, SecurityConfig
│       │   ├── controller/        # Auth, Interview, Question, Dashboard REST APIs
│       │   ├── dto/               # Request DTOs (Interview, ProfileAnalysis, Answer, Auth)
│       │   ├── entity/            # User, Interview, Question, Answer, Evaluation
│       │   ├── repository/        # FirestoreStoreHelper + Firestore/In-Memory repositories
│       │   └── service/           # ResumeAnalyzer, InterviewAIService, AuthContext, Services
│       ├── main/resources/        # application.properties & firebase-service-account.example.json
│       └── test/                  # JUnit 5 & MockMvc integration tests
└── frontend/
    ├── vercel.json                # SPA routing fallback for React Router
    ├── package.json
    └── src/
        ├── components/            # Navbar, Sidebar, QuestionCard, ScoreCard, Card, Button, ErrorBoundary
        ├── pages/                 # Dashboard, InterviewSetup, Interview, Result, Login, Register, Profile
        └── services/              # api.js (Axios + auth headers), firebase.js (v10 modular SDK)
```

---

## 📝 License

Licensed under the MIT License.

<div align="center">

⭐ Star this repository if you found it helpful!

</div>
