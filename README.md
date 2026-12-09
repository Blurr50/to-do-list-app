# To-Dodo List

To-Dodo List is a lightweight Java desktop application that helps small teams plan, share, and track their tasks in one place. Users create an account, join a shared workspace with a short invite code, and create, assign, and organize tasks together. The wording and design are calm and encouraging ("little wins", "less overwhelm") so a to-do list feels motivating instead of overwhelming.

**GitHub:** [github.com/Blurr50/to-do-list-app](https://github.com/Blurr50/to-do-list-app)

![Team to-do list dashboard](dashboard.png)

---

## Table of Contents

- [Why To-Dodo List?](#why-to-dodo-list)
- [Features](#features)
- [Screenshots](#screenshots)
- [Tech Stack](#tech-stack)
- [Architecture](#architecture)
- [Getting Started](#getting-started)
- [Testing](#testing)
- [Challenges and Lessons Learned](#challenges-and-lessons-learned)
- [Roadmap](#roadmap)
- [Team](#team)
- [Credits](#credits)

---

## Why To-Dodo List?

Teams often track work through scattered chats, notes, and spreadsheets, which makes it hard to see what needs doing and who is responsible for it. Full project-management suites solve this, but they can be too heavy for student groups, small teams, or people starting a new project.

To-Dodo List sits between these two options: a lightweight tool with a gentle learning curve that still supports real collaboration.

**Objectives:** simple tracking, easy teamwork, clear progress, and a calm design.

## Features

- **Username, password, and invite code system:** create an account, sign in, and join a team with a short invite code.
- **Team workspaces:** create a new list and share its invite code so teammates can join.
- **Task management:** add, view, complete, and delete tasks.
- **Rich task details:** title, optional description, due date, priority (Low, Medium, High), and status (To do, In progress, Completed).
- **Assignments:** assign a task to yourself or to a teammate.
- **Multiple ways to filter tasks:** filter by status, sort by due date, priority, title, or newest, and search by name.
- **Progress at a glance:** the dashboard shows total, to-do, in-progress, and completed counts, plus a "Little wins so far" progress bar.
- **Team panel and sidebar:** see the team creator and teammates, and move between Team to-do list, My tasks, Completed, and Team Info.
- **Great UI design:** every screen shares the same layout, colors, and friendly tone.
- **Persistent storage:** accounts and tasks are saved in a SQLite database.

## Screenshots

### Sign in
![Sign in screen](docs/login.png)

### Join or create a team
![Join a to-do list screen](docs/join-team.png)

### Invite ready
![Invite ready screen](docs/invite-ready.png)

### Team to-do list (dashboard)
![Team to-do list dashboard](docs/dashboard.png)

### Add task
![Add task screen](docs/add-task.png)

## Tech Stack

| Area | Technology |
| --- | --- |
| Language | Java (JavaSE-21) |
| User interface | Java Swing, designed with Eclipse WindowBuilder |
| Database | SQLite (via the SQLite JDBC driver JAR) |
| Testing | JUnit, with Mockito to simulate the database |
| IDE | Eclipse |

## Architecture

The app uses a **controller frame with one `JPanel` class per page**. A single `AppFrame` owns a `CardLayout` and switches between the pages, so each screen stays small and separate.

![UML class diagram](uml-class-diagram.png)

| Class | Responsibility |
| --- | --- |
| `Main` | Entry point. Creates the `AppFrame`. |
| `AppFrame` | Controller. Holds the `CardLayout` and root `JPanel`, switches pages with `showPage(name)`, and updates shared UI such as the welcome label, invite code, and task list (`refreshTasks`). |
| `ToDodoLogin` | Login page. Reads the username and password and calls `authenticate(user, pass)`. |
| `NewAccount` | Account creation page. Username, password, password confirmation, and invite code. |
| `ToDodoList` | Main page. Shows the welcome message, invite code, and the task list. |
| `AddTask` | Page for creating a task with a name and description. |

**Design decision:** Account creation and new list creation were split into their own pages late in development, once it was clear that one combined form was too crowded.

## Getting Started

### Prerequisites

- [JDK 21](https://adoptium.net/) or newer
- [Eclipse IDE for Java Developers](https://www.eclipse.org/downloads/) with the **WindowBuilder** plugin
- The **SQLite JDBC driver** JAR (see below)

### Installation

1. **Clone the repository**
   ```bash
   git clone https://github.com/Blurr50/to-do-list-app.git
   ```
2. **Import into Eclipse**
   - Choose **File → Import → General → Existing Projects into Workspace**.
   - Select the cloned `to-do-list-app` folder and click **Finish**.
3. **Add the SQLite JDBC driver (if it isn't already on the build path)**
   - Download the JAR from the [xerial/sqlite-jdbc releases](https://github.com/xerial/sqlite-jdbc/releases) on GitHub.
   - Right-click the project, choose **Build Path → Configure Build Path → Libraries → Add External JARs**, and select it.
4. **Check the images**
   - Make sure `dodo.png` and `team.png` are in `src/images`.
5. **Clean and build**
   - Choose **Project → Clean**.

### Run the application

Right-click `Main.java` in the Package Explorer and choose **Run As → Java Application**.

### Edit the screens visually

Open a page class, choose **Open With → WindowBuilder Editor**, and switch to the **Design** tab.

## Testing

Unit tests use **JUnit**, and **Mockito** replaces the real database so tests run quickly and don't touch real data.

To run them in Eclipse, right-click the test class (or the test folder) and choose **Run As → JUnit Test**.

A couple of classes were changed to expose the fields and methods the tests needed, so the visibility there is slightly wider than it would be in a minimal design.

## Challenges and Lessons Learned

1. **Setting up the SQLite database.** Many guides were outdated, and we couldn't find the driver file at first. We eventually found the JAR on GitHub.
2. **Sharing JRE libraries through Git.** Without the libraries, the project wouldn't run after a pull. We learned to add them to the Java project's build path manually so the repository works for everyone who downloads it.
3. **Testing Swing code.** JUnit testing was harder than expected. Mockito helped by simulating the database.

### Troubleshooting

- **"Unresolved compilation problem" at runtime:** open the **Problems** tab in Eclipse. It usually means a missing library, a missing import, or a package or class name that doesn't match its file.
- **Database or `ClassNotFoundException` errors:** the SQLite JDBC JAR is missing from the build path. See the installation steps.
- **Images don't show:** confirm the files are in `src/images`, refresh the folder (**F5**), and run **Project → Clean**.

## Roadmap

- [ ] Due-date reminders
- [ ] Edit task details from the dashboard
- [ ] QR code sharing for invite codes
- [ ] Dark mode

## Team

- Selene Myhre
- Leonardo Arzola
- Helen Cun

## Credits

- All artwork rights go to **Takashi Mifune**.
- The name "ToDodoList" came from being bored and thinking of a dodo bird.
