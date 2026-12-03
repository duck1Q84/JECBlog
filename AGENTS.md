# AGENTS.md

## Project Overview

Project name: JECBlog

JECBlog is a graduation project for building a multi-user technical blog system.

The main goal is to allow users to register accounts, write and publish technical articles in Markdown, classify articles using categories and tags, search articles, and interact through likes and comments.

The application uses a frontend-backend separated architecture.

---

## Technology Stack

### Frontend

- Vue 3
- Vite
- Vue Router
- Pinia
- Axios

### Backend

- Java 17 or later
- Spring Boot 3
- Spring Web
- Spring Security
- Spring Data JPA
- Bean Validation
- JWT
- Maven

### Database

- Microsoft SQL Server (Server: `10.32.97.1\SOTSU`; Database: `25jn01_G08`; Schema: `dbo`; SQL Server Authentication). Use DB_URL, DB_USERNAME and DB_PASSWORD environment variables; never commit real credentials.

---

## Project Structure

The repository should use the following structure:

JECBlog/
- frontend/
- backend/
- docs/
- README.md
- AGENTS.md
- .gitignore

Do not place backend code inside frontend or frontend code inside backend.

---

## Architecture Rules

The backend must follow this basic structure:

Controller
↓
Service
↓
Repository
↓
Database

Controllers must not directly access repositories.

Business logic should be implemented in the Service layer.

Repositories should only handle database access.

---

## DTO Rules

Do not expose JPA Entity objects directly through REST APIs.

Use DTOs for:

- API request data
- API response data
- validation
- hiding sensitive fields

Passwords and other sensitive fields must never appear in API responses.

---

## REST API Rules

All backend APIs should use the prefix:

/api

Examples:

POST /api/auth/register
POST /api/auth/login

GET /api/articles
GET /api/articles/{id}

POST /api/articles
PUT /api/articles/{id}
DELETE /api/articles/{id}

Use appropriate HTTP methods and HTTP status codes.

---

## Authentication

Authentication must use JWT.

Passwords must be stored using BCrypt or another secure password hashing method.

JWT secrets must not be hard-coded in source code.

Use environment variables or external configuration for:

- JWT_SECRET
- DB_PASSWORD
- other sensitive credentials

---

## User Roles

The system has the following roles:

### Guest

Can:

- view published articles
- search articles
- view categories
- view tags

Cannot:

- create articles
- edit articles
- delete articles
- like articles
- post comments

### User

Can:

- create articles
- edit own articles
- delete own articles
- manage own profile
- like articles
- post comments

A normal user must never be able to edit or delete another user's article.

This rule must be enforced by the backend.

### Admin

Can manage:

- all users
- all articles
- all comments
- categories
- tags

Admin-only APIs must verify ADMIN role on the backend.

---

## Article Rules

Articles should support:

- title
- Markdown content
- category
- multiple tags
- draft status
- published status
- author
- created date
- updated date

Markdown preview is handled by the frontend.

The backend stores Markdown source text.

---

## Database Rules

Prefer Spring Data JPA / Hibernate for database access.
MySQL-specific SQL is prohibited. Any native SQL must be compatible with Microsoft SQL Server.
Never modify or delete existing school practice tables or their data. JECBlog may create only its own project tables.
Use snake_case for database table and column names.
All JECBlog tables, including join tables, must use the jecblog_ prefix.
Before adding an entity or enabling ddl-auto=update, inspect existing table names in the target schema and confirm no collision with unrelated school tables.
Use explicit @Table and @JoinTable names. Never map unrelated existing tables.
Do not create a new database or drop existing school tables. Never use create/create-drop against the school database; create-drop is allowed only for isolated H2 tests.

Examples:

jecblog_users
jecblog_articles
jecblog_categories
jecblog_tags
jecblog_article_tags
jecblog_comments
jecblog_likes

Examples of column names:

created_at
updated_at
display_name
author_id

Primary keys should use:

id

Foreign keys should use:

xxx_id

Example:

user_id
article_id
category_id

---

## Frontend Rules

Use Vue 3 Composition API.

Use Vue Router for page navigation.

Use Pinia for global state where necessary.

Use Axios for backend API communication.

API-related code should be separated from Vue page components.

For example:

src/
- api/
- components/
- views/
- stores/
- router/

Do not place all logic inside one Vue component.

---

## Validation

Frontend validation improves user experience.

Backend validation is mandatory.

Never rely only on frontend validation.

Validate important fields such as:

- email
- password
- title
- article content
- category
- comment content

---

## Error Handling

Backend errors should return consistent responses.

Do not expose stack traces or internal server details to users.

Handle common errors such as:

- 400 Bad Request
- 401 Unauthorized
- 403 Forbidden
- 404 Not Found
- 409 Conflict
- 500 Internal Server Error

---

## Security

Never commit:

- passwords
- JWT secrets
- database credentials
- API keys
- .env files

Do not disable Spring Security just to make a feature work.

Authorization must be enforced by the backend.

---

## Testing Rules

After implementing backend changes, run:

Windows:

./mvnw.cmd test

or:

.\mvnw.cmd test

After implementing frontend changes, run:

npm.cmd run build

Fix build or test failures before considering a task complete.

---

## Git Rules

Do not make unrelated changes in the same task.

Recommended branch naming:

feature/auth
feature/article
feature/category-tag
feature/search
feature/comment
feature/admin

Recommended commit examples:

feat: implement user login

feat: add article creation API

fix: prevent users from editing other users articles

docs: update API documentation

---

## Development Policy

Implement the project step by step.

Recommended order:

1. Project setup
2. Database design
3. User registration
4. Login and JWT
5. Article CRUD
6. Markdown frontend
7. Category and tags
8. Search
9. Profile and My Page
10. Likes
11. Comments
12. Admin functions
13. Ranking
14. Responsive design
15. Optional AI features

Do not implement optional or advanced features before the core system works.

---

## AI Agent Rules

Before changing code:

1. Read AGENTS.md.
2. Inspect existing code.
3. Reuse existing patterns.
4. Do not duplicate existing functionality.
5. Do not make large unrelated refactors.

After changing code:

1. Run tests.
2. Run build.
3. Fix failures.
4. List changed files.
5. Summarize what was implemented.
6. Explain how to manually verify the feature.

If requirements are unclear, explain the ambiguity before making a major design decision.

Do not add major features that are not part of the project specification.