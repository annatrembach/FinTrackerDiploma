# Personal Finance Tracker System with AI
 
## Overview
 
**Personal Finance Tracker System** is a microservices-based web application that helps users manage, monitor and analyze their personal finances. It combines asynchronous messaging, vector search and Large Language Models (LLMs) to provide financial assistance, automated analytics and natural language interaction.
 
Users can manage income and expenses, monitor financial goals, schedule recurring transactions, visualize statistics, receive AI-powered recommendations, connect their own AI client through **MCP**, and import receipts from **Silpo**.
 
---
 
## Table of Contents
 
- [Features](#features)
- [Technology Stack](#technology-stack)
- [System Architecture](#system-architecture)
- [Project Structure](#project-structure)
- [Getting Started](#getting-started)
- [Microservices](#microservices)
- [API Reference](#api-reference)
- [Artificial Intelligence](#artificial-intelligence)
- [MCP Server](#mcp-server)
- [Silpo Integration](#silpo-integration)
- [Application Screenshots](#application-screenshots)
- [Known Limitations](#known-limitations)
 
---
 
# Features
 
- User registration and authentication using JWT
- Income and expense management
- Financial goals management
- Scheduled and recurring transactions
- Interactive financial dashboard
- AI-powered financial assistant with tool calling
- Documentation assistant using RAG
- AI financial analysis and recommendations
- Automatic goal updates through asynchronous messaging
- Semantic search using vector embeddings
- Chat context persistence with Redis
- Read-only MCP server for external AI clients
- Import of the last in-store Silpo receipt as an expense (backend)
 
---
 
# Technology Stack
 
## Backend
 
| Component | Java | Spring Boot |
|---|---|---|
| API Gateway, User, Transaction, Goal services | 17 | 3.4.3 |
| AI Service | 21 | 4.0.5 |
 
- Spring Cloud Gateway
- Spring Security
- Spring Data JPA / Hibernate
- REST API
- Maven (wrapper included in every service)
 
## Artificial Intelligence
 
- Spring AI 2.0.0-M4
- OpenRouter LLM (OpenAI-compatible API)
- Text Embeddings Inference (TEI) in Docker, `all-MiniLM-L6-v2` (384 dimensions)
- Retrieval-Augmented Generation (RAG)
- AI Tool Calling
- Model Context Protocol (MCP): server and client
 
## Data and Messaging
 
- PostgreSQL + pgvector
- Redis
- RabbitMQ
 
## Frontend
 
- React 19
- Redux Toolkit, TanStack Query, React Router
- Material UI, Bootstrap
- Chart.js
- Axios
 
---
 
# System Architecture
 
The application follows a **microservices architecture**.
 
```
                +----------------------+
                |    React Frontend    |
                |        (3000)        |
                +----------+-----------+
                           |
                      API Gateway                 MCP client
                         (8080)                       |
                           |                          | /mcp
      ----------------------------------------        |
      |            |             |           |        |
 User Service  Transaction  Goal Service  AI Service <-
    (8081)    Service (8082)   (8083)       (8084) ------> Silpo MCP
                   |             ^            |
                   +--RabbitMQ---+            |
      |            |             |            |
      +------------+------+------+------------+
                          |
              PostgreSQL + pgvector (5433)
 
 AI Service also uses: Redis (6379), TEI embeddings (8085), OpenRouter
```
 
All services currently share a single PostgreSQL database, `FinanceTracker`.
 
---
 
# Project Structure
 
```
FinTrackerDiploma/
├── ApiGatewayService/       # request routing
├── UserService/             # auth and user profiles
├── TransactionService/      # transactions, categories, schedules
├── GoalService/             # financial goals
├── AIService/               # chat, RAG, analysis, MCP, Silpo
├── finance-tracker-front/   # React application
├── pages/                   # screenshots
└── docker-compose.yml       # infrastructure
```
 
---

 
# Microservices
 
## API Gateway
 
- Request routing
- Centralized entry point
 
## User Service
 
- User registration and authentication
- Password encryption
- JWT issuing
- User profile management
 
## Transaction Service
 
- Income and expense management
- Scheduled and recurring transactions (one-time, daily, weekly, monthly)
- Categories
- Publishes transaction events to RabbitMQ
 
## Goal Service
 
- Financial goals and savings progress
- Goal completion
 
The service consumes transaction events from RabbitMQ. When an **income** transaction linked to a goal is created, the goal's progress is updated, and the goal is marked as completed once the target is reached.
 
## AI Service (8084)
 
- AI chat with tool calling
- Documentation assistant (RAG)
- Financial analysis and recommendations
- MCP server
- Silpo integration
 
---
 
# API Reference
 
Protected requests use the header `Authorization: Bearer <jwt>`.
 
| Method | Path | Description |
|---|---|---|
| POST | `/auth/signup`, `/auth/signin` | Register, sign in |
| GET | `/api/users/profile` | Current user profile |
| POST | `/api/transactions/create` | Create a transaction |
| PUT / DELETE | `/api/transactions/update/{id}`, `/api/transactions/delete/{id}` | Edit, delete |
| GET | `/api/transactions/user/{userId}` | User's transactions |
| GET | `/api/transactions/balance/{userId}` | Balance, income, expenses |
| GET | `/api/transactions/monthly-summary/{userId}` | Monthly summary |
| GET | `/api/transactions/filter` | Filter by type and category, sort |
| GET, POST, PUT, DELETE | `/api/categories` | Categories |
| POST, GET, PUT, DELETE | `/api/scheduled-transactions/**` | Scheduled transactions |
| POST, GET, PUT, DELETE | `/api/goals/**` | Financial goals |
| POST | `/api/ai/chat` | AI assistant |
| POST | `/api/ai/analyze` | Financial analysis |
| POST | `/api/ai/doc` | Documentation question |
| POST | `/api/ai/doc/reingest` | Rebuild the documentation index |
| POST | `/api/silpo/connect` | Start Silpo authorization |
| GET | `/api/silpo/callback` | OAuth redirect |
| GET | `/api/silpo/status` | Connection status |
| POST | `/api/silpo/sync` | Import the last receipt |
| DELETE | `/api/silpo/connection` | Disconnect Silpo |
 
---
 
# AI
 
## Retrieval-Augmented Generation (RAG)
 
The application uses a RAG pipeline to answer questions about itself. Source documents are located in `AIService/src/main/resources/docs/`.

 
## AI Tool Calling
 
The assistant understands natural language requests and invokes backend operations: create, read, update and delete for goals, transactions and scheduled transactions, plus profile lookup and documentation search.
 
Examples:
 
- "Add an expense of \$20 for coffee."
- "Create a savings goal."
- "Show my transactions."
- "Delete my last expense."
- "How much did I spend this month?"
 
## AI Financial Analysis
 
The system analyzes up to 200 historical transactions and generates personalized insights:
 
- Spending trends and category distribution
- Income versus expenses
- Financial health evaluation
- Savings recommendations
 
## Anomaly Detection
 
The AI highlights unusual behavior, such as spending spikes, significant month-to-month changes and budget overruns.
 
---
 
# MCP Server
 
AIService exposes a **read-only** MCP server, so external AI clients can query financial data but cannot change it.
 
- Endpoint: `http://localhost:8084/mcp` 
- Transport: Streamable HTTP
- Authentication: the application's JWT in the `Authorization` header
 
| Tool | Description |
|---|---|
| `getUserTransactions` | All user transactions |
| `getTransactionById` | One transaction |
| `getFilteredTransactions` | Filter by type and category, sort |
| `getUserBalance` | Balance, income, expenses |
| `getMonthlySummary` | Monthly summary |
| `getUserGoals` | Goals, optionally by status |
| `getGoalById` | One goal |
| `getMyProfile` | Current user profile |
| `searchDocs` | Search the documentation |

 
---
 
# Silpo Integration
 
AIService also acts as an **MCP client** of `https://mcp.silpo.ua` and imports the user's last in-store receipt as an expense.
 
1. The user calls `POST /api/silpo/connect` and opens the returned authorization URL.
2. Silpo authorization uses OAuth 2.0 with PKCE and is separate from the application's JWT.
3. Access tokens are stored encrypted (AES-GCM).
4. `POST /api/silpo/sync` loads the last receipt and creates an `EXPENSE` transaction.
5. Imported receipts are recorded, so the same receipt is not added twice.
 
Silpo requires a selected branch and time slot in the shopping cart. If they are missing, add any item to the cart in Silpo and sync again.
 
---
 
# Application Screenshots
 
## Dashboard
 
A quick overview of the current balance, recent transactions, savings goals and income/expense charts.
 
<p align="center">
  <img src="pages/DashboardPage.png" alt="Dashboard" width="900"/>
</p>
 
## Transactions
 
Add, edit, delete, filter and sort transactions, and manage categories.
 
<p align="center">
  <img src="pages/TransactionsPage.png" alt="Transactions" width="900"/>
</p>
 
## Scheduled Transactions
 
Calendar of recurring payments and income with automatic execution.
 
<p align="center">
  <img src="pages/PlannedTransactions.jpg" alt="Scheduled Transactions" width="900"/>
</p>
 
## Financial Goals
 
Create goals and track progress, with automatic updates via RabbitMQ.
 
<p align="center">
  <img src="pages/GoalsPage.png" alt="Goals" width="900"/>
</p>
 
## AI Financial Assistant
 
Natural language chat powered by Spring AI and OpenRouter.
 
<p align="center">
  <img src="pages/AIChat.jpg" alt="AI Chat" width="900"/>
</p>
 
## AI Documentation Assistant
 
Context-aware answers about the application using RAG.
 
<p align="center">
  <img src="pages/RAG.jpg" alt="AI Documentation" width="900"/>
</p>
 
## AI Financial Analysis
 
Spending trends, expense distribution, financial health score, anomalies and recommendations.
 
<p align="center">
  <img src="pages/AIAnalyze_P.jpg" alt="AI Analysis" width="900"/>
  <img src="pages/AIAnalyze_F.jpg" alt="AI Analysis" width="900"/>
  <img src="pages/AIAnalyze_S.jpg" alt="AI Analysis" width="900"/>
</p>
 
---