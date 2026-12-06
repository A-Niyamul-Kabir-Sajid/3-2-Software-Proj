# ClassSync full run flow

The diagram below shows the main runtime path from opening the frontend through authentication and classroom features.

```mermaid
flowchart TD
    User[User opens ClassSync] --> Browser[Browser loads frontend]
    Browser --> Config[Load runtime API configuration]
    Config --> Login{Logged in?}

    Login -->|No| LoginPage[Login or registration page]
    LoginPage --> AuthRequest[POST /api/v1/auth/login or /register]
    AuthRequest --> Security[Spring Security and JWT authentication]
    Security --> UserDB[(PostgreSQL users and roles)]
    UserDB --> Token[JWT response]
    Token --> Browser

    Login -->|Yes| ClassroomList[GET /api/v1/classrooms]
    ClassroomList --> ClassroomService[Classroom service and membership checks]
    ClassroomService --> UserDB
    ClassroomService --> ClassroomDB[(PostgreSQL classroom data)]
    ClassroomDB --> Hub[My classrooms screen]

    Hub --> Open[Open approved classroom]
    Open --> Workspace[Load classroom workspace]
    Workspace --> WorkspaceAPIs[Load notices, routine, feed, polls, notifications, files and chat]
    WorkspaceAPIs --> ClassroomDB
    WorkspaceAPIs --> RoutineDB[(Routine and subject records)]
    WorkspaceAPIs --> FileStore[(Local or Google Drive files)]
    WorkspaceAPIs --> WorkspaceUI[Render classroom tabs]

    WorkspaceUI --> Routine[Section routine tabs and 2D timetable]
    Routine --> RoutineAPI[Routine API]
    RoutineAPI --> RoutineDB
    RoutineAPI --> Conflict[Teacher conflict and exception checks]
    Conflict --> RoutineDB

    WorkspaceUI --> Coursework[Assignments, forms and polls]
    Coursework --> StaffCheck{CR or teacher?}
    StaffCheck -->|Yes| CreateCoursework[Create, publish, edit or archive]
    StaffCheck -->|No| StudentActions[View, submit or vote]
    CreateCoursework --> ClassroomDB
    StudentActions --> ClassroomDB

    WorkspaceUI --> Chat[Classroom chat]
    Chat --> STOMP[WebSocket/STOMP connection]
    STOMP --> ChatService[Chat service]
    ChatService --> ClassroomDB
    ChatService --> Notifications[Durable notifications]
    Notifications --> WorkspaceUI

    WorkspaceUI --> Assistant[Classroom AI assistant]
    Assistant --> RAG[Collect and retrieve classroom documents]
    RAG --> ClassroomDB
    RAG --> LLM{LLM API configured?}
    LLM -->|Yes| Gemini[Gemini-compatible LLM]
    LLM -->|No| Fallback[Deterministic fallback assistant]
    Gemini --> Answer[Formatted answer or confirmed action preview]
    Fallback --> Answer
    Answer --> Assistant
    Assistant --> Confirm{Action requires confirmation?}
    Confirm -->|No| WorkspaceUI
    Confirm -->|Yes| Apply[CR or teacher confirms action]
    Apply --> ClassroomDB
    Apply --> Notifications

    WorkspaceUI --> Drive[Google Drive settings]
    Drive --> DriveRole{CR?}
    DriveRole -->|No| FilesOnly[View classroom files]
    DriveRole -->|Yes| OAuth[Google OAuth authorization]
    OAuth --> DriveCallback[Frontend callback page]
    DriveCallback --> DriveAPI[Complete Drive connection]
    DriveAPI --> GoogleDrive[Google Drive API]
    GoogleDrive --> FileStore

    subgraph Deployment[Build and deployment]
        Push[Git push or pull request] --> Actions[GitHub Actions]
        Actions --> Tests[Maven tests and verification]
        Tests --> Images[Docker image builds]
        Images --> Render[Render or Railway deployment]
        Render --> Services[Frontend, Spring Boot API and PostgreSQL]
    end

    Services --> Browser
```

## Runtime components

| Layer | Technology | Responsibility |
|---|---|---|
| Frontend | HTML, CSS and vanilla JavaScript | Screens, forms, PWA shell and API calls |
| API | Spring Boot | REST endpoints, validation and application services |
| Security | Spring Security, JWT and BCrypt | Authentication and role-based access |
| Database | PostgreSQL | Users, classrooms, routines, coursework and notifications |
| Realtime | WebSocket/STOMP | Classroom chat and live notifications |
| AI | Retrieval layer plus Gemini-compatible LLM | Classroom-scoped answers and confirmed actions |
| Storage | Local files or Google Drive | Classroom attachments and downloads |
| Delivery | Docker, GitHub Actions, Render and Railway | Build, test and deployment |
