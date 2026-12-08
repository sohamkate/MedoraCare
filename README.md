# 💊 Medora Care — Smart Medicine Reminder & Adherence Tracker

**Medora Care** is an Android application designed to help users manage their medicine schedules, receive timely reminders, track doses, monitor medicine stock, and review medication adherence. It also includes an AI Assistant powered by the Google Gemini API through a Cloudflare Worker backend.

The application focuses on simplifying everyday medicine management through a user-friendly interface, local data storage, scheduled notifications, and AI-based assistance.

---

## 📱 Project Overview

Managing multiple medicines and remembering their schedules can be difficult. Missing scheduled doses and forgetting to monitor medicine stock can affect daily medication routines.

Medora Care aims to make this process easier by providing medicine management, scheduled reminders, dose tracking, stock monitoring, and adherence analytics in one Android application.

## ✨ Features

### 1. Medicine Management
- Add new medicines with relevant details.
- View saved medicine information.
- Edit existing medicine details.
- Search and delete medicine.
- Manage medicine schedules and reminder times.

### 2. Medicine Reminders
- Schedule medicine reminders using Android AlarmManager.
- Receive notifications at scheduled times, subject to Android permissions and device restrictions.
- Manage individual reminder settings.
- Snooze active reminders, where supported by the application.

### 3. Dose Tracking
- Record medicine doses as taken or missed.
- Maintain dose history.
- View previous medication records.
- Track medication activity through stored dose logs.

### 4. Medicine Stock Management
- Maintain current medicine stock information.
- Monitor available medicine quantities.
- Receive low-stock alerts.

### 5. Adherence Analytics
- View medication adherence information based on recorded dose data.
- Review dose history and medication activity.
- Understand recorded medication-taking patterns.

### 6. AI Assistant
- Ask questions through the in-app AI Assistant.
- Receive AI-generated responses using the Google Gemini API.
- Communicate with Gemini through a Cloudflare Worker backend.
- Keep the Gemini API key on the backend rather than directly inside the Android application.

### 7. Additional Features
- English and Hindi language selection.
- Medicine-related image support.
- Simple Android user interface.

*Feature availability depends on the implemented application version and device permissions.*

---

## 🛠️ Technology Stack

| Technology | Purpose |
|---|---|
| Kotlin 2.2.10 | Android application development |
| XML | User interface layouts |
| Android Studio | Development environment |
| Android SDK | Android application platform |
| Room Database 2.8.0 | Local data storage |
| SQLite 3.50.6 | Database engine |
| AlarmManager | Scheduled medicine reminders |
| Android Notifications | Reminder notifications |
| WorkManager 2.10.5 | Deferrable background tasks |
| Cloudflare Workers | AI backend |
| Google Gemini API | AI-generated responses |
| KSP 2.3.10 | Kotlin Symbol Processing for Room |
| Git & GitHub | Version control and source code management |

### Development Configuration

- Compile SDK: 37
- Minimum SDK: 24
- Target SDK: 36
- Java Compatibility: 11
- Android Gradle Plugin: 9.4.1

---

## 🏗️ Application Architecture

Medora Care uses a local-first Android application architecture with a separate backend for AI communication.

### Main Components

**1. Android Application**
- Developed using Kotlin and XML.
- Handles application screens, user interactions, medicine management, and reminder functionality.
- Communicates with the AI backend when the user submits a question.

**2. Room Database**
- Stores medicine information locally.
- Stores reminder times and dose records.
- Maintains scheduled medicine dates.

**3. Android AlarmManager**
- Schedules medicine reminder events.
- Works with Android notification functionality to notify users.

**4. Cloudflare Worker**
- Receives requests from the Android application.
- Validates incoming message input.
- Sends requests to the Gemini API.
- Returns the generated response to the application.

**5. Google Gemini API**
- Processes user questions.
- Generates AI responses for the AI Assistant.

### AI Assistant Communication Flow

```text
        User
         |
         v
  Medora Care Android App
         |
         v
   Cloudflare Worker
       (Backend)
         |
         v
   Google Gemini API
         |
         v
  AI-Generated Response
         |
         v
   Cloudflare Worker
         |
         v
  Android Application
         |
         v
    Display Response
```

---

## 🗄️ Database Design

The application uses Room Database, which provides an abstraction layer over SQLite.

The main database entities are:

| Entity | Description |
|---|---|
| Medicine | Stores medicine details, stock information, and schedule settings |
| MedicineTime | Stores individual reminder times associated with medicines |
| DoseLog | Stores dose records, scheduled times, and dose status |
| MedicineScheduledDate | Stores scheduled dates associated with medicines |

The `MedicineTime` entity is associated with a medicine through `medicineId`. This structure allows one medicine to have multiple reminder times.

---

## 🌐 Offline and Online Functionality

Medora Care supports local medicine management through Room Database.

**Offline-supported functionality:**
- Access locally stored medicine information.
- Manage locally stored medicine schedules.
- View locally stored dose records.
- Use scheduled reminders when Android permissions and device settings allow them.

**Internet-dependent functionality:**
- Send questions to the AI Assistant.
- Communicate with the Cloudflare Worker.
- Receive responses from the Google Gemini API.

The AI Assistant requires an active internet connection and an available backend service.

---

## 🚀 Getting Started

Follow these steps to download, configure, and run Medora Care on your Android device or emulator.

### Prerequisites

Before starting, make sure you have installed:

- **Android Studio** – For opening and running the project.
- **Android SDK** – Compatible with the project's configuration.
- **JDK** – Compatible with the project's Gradle and Android Gradle Plugin requirements.
- **Git** – For cloning the repository.
- **Android Device or Emulator** – For running the application.

### 1. Clone the Repository

Open a terminal or command prompt and execute:

```bash
git clone https://github.com/sohamkate/MedoraCare.git
```

Navigate to the cloned project directory:

```bash
cd MedoraCare
```

### 2. Open the Project in Android Studio

1. Launch Android Studio.
2. Select **Open** from the welcome screen.
3. Navigate to the cloned `MedoraCare` folder.
4. Select the project folder and open it.
5. Allow Android Studio to complete Gradle synchronization and download the required dependencies.

### 3. Configure the AI Assistant Backend

Medora Care uses a Cloudflare Worker backend to communicate with the Google Gemini API.

To enable the AI Assistant:

1. Set up and deploy the Cloudflare Worker backend.
2. Obtain a Google Gemini API key.
3. Configure the API key as a secret in the Cloudflare Worker environment.
4. Configure the Android application's backend endpoint to point to your deployed Cloudflare Worker URL.
5. Ensure the backend is deployed and accessible.

**Important Security Note:**
- Never hardcode your Gemini API key in the Android application.
- Do not upload API keys, passwords, or private credentials to GitHub.
- Keep sensitive API credentials securely stored as backend secrets.

*Note: The AI Assistant requires an active internet connection and a properly configured backend. The Android application can still use its local medicine-management features without the AI backend.*

### 4. Run the Application

1. Connect an Android device using USB debugging or start an Android emulator.
2. Allow the required permissions, such as notification permissions.
3. Select the **app** run configuration in Android Studio.
4. Click the **Run ▶** button.
5. Wait for the application to install and launch on your device or emulator.

### 5. Start Using Medora Care

After successful installation:

- Add your medicine details.
- Set medicine schedules and reminder times.
- Receive scheduled medicine notifications.
- Track doses and monitor medicine stock.
- Review your medication history and adherence information.
- Use the AI Assistant when its backend is configured.

## 🔐 Privacy and Security

- Medicine information and dose records are stored locally using Room Database.
- AI requests are sent to the Cloudflare Worker backend.
- The Gemini API key is intended to remain on the backend rather than being embedded in the Android application.
- AI functionality requires an internet connection.
- AI-generated information should not be treated as a replacement for professional medical advice.

Users should consult a qualified healthcare professional for decisions about medicine dosage, drug interactions, and treatment changes.

---

## 🧪 Testing

The application has been tested for its implemented functionality, including:

- Application launch and navigation.
- Adding and managing medicine records.
- Saving and retrieving local database information.
- Medicine reminder scheduling and notifications.
- Dose history and tracking.
- Stock management.
- AI Assistant communication.
- Handling invalid input and network-related failures.

Issues identified during testing were corrected and the affected functionality was tested again.

---

## 📸 Application Screenshots

### 🏠 Home Dashboard
<img src="screenshots/Home-Dashboard.jpeg" width="300" alt="Home Dashboard">

### 💊 Add Medicine
<img src="screenshots/Add-Medicine.jpeg" width="300" alt="Add Medicine">

### 📊 Adherence Analytics
<img src="screenshots/Adherence-Analytics.jpeg" width="300" alt="Adherence Analytics">

### 🤖 AI Assistant
<img src="screenshots/AI-Assistant.jpeg" width="300" alt="AI Assistant">

### 📋 Dose History
<img src="screenshots/Dose-History.jpeg" width="300" alt="Dose History">
---

## 🔮 Future Enhancements

Potential improvements for future versions include:

- Enhanced reminder reliability across different Android devices.
- Improved application security and privacy controls.
- Additional analytics and medication reports.
- Improved AI Assistant safeguards and response handling.
- Better accessibility and user experience.
- User testing and evaluation with a wider group of people.

---

## ⚠️ Disclaimer

Medora Care is an educational Android application developed as a diploma project. It is intended to assist with medicine schedule organization and dose tracking.

It does not diagnose medical conditions, prescribe medicines, or replace professional medical advice. Reminder notifications and AI-generated responses may have limitations.

---

## 👨‍💻 Project Information

**Project Name:** Medora Care  
**Project Type:** Diploma Final-Year Group Project 
**Domain:** Mobile Application Development and Healthcare Assistance  
**Course:** Diploma in Computer Engineering  
**Institution:** Government Polytechnic Daman  
**University:** Gujarat Technological University (GTU)

## 👥 Team Contributions

Medora Care was developed as a Diploma Final-Year Group Project. Each team member had a specific responsibility and contributed to the project.

| Team Member | Role | Contribution |
|---|---|---|
| **Soham Kate** | Team Leader & Android Developer | Led the project and handled Android application development, Kotlin programming, XML layouts, Room Database integration, medicine reminders, dose tracking, stock management, adherence analytics, and AI Assistant integration. |
| **Shreya Nagose** | Tester | Tested the application, checked its functionality, identified issues, and helped verify the application's behavior. |
| **Amarnath Yadav** | UI Designer | Designed the application's user interface and screen layouts. |

### Individual Contribution

As the Team Leader and Android Application Developer, I independently handled the core development and implementation of Medora Care. My responsibilities included Kotlin programming, XML-based UI implementation, Room Database integration, medicine reminder functionality, dose tracking, stock management, adherence analytics, and AI Assistant integration.

The other team members contributed to application testing and UI design.
---

## 📚 References

- [Android Developers](https://developer.android.com/)
- [Kotlin Documentation](https://kotlinlang.org/docs/home.html)
- [Android Room Database](https://developer.android.com/training/data-storage/room)
- [Android AlarmManager](https://developer.android.com/reference/android/app/AlarmManager)
- [Cloudflare Workers Documentation](https://developers.cloudflare.com/workers/)
- [Google Gemini API Documentation](https://ai.google.dev/gemini-api/docs)
- [GitHub Documentation](https://docs.github.com/)

---

**Developed with Kotlin, XML, Room Database, Android Studio, Cloudflare Workers, and Google Gemini API.**

⭐ If you find this project useful, consider giving the repository a star.
