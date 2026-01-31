# Neuropal Web Application

A comprehensive web application designed for caregivers to manage educational concepts, tasks, and track progress for children. Built with Flask and Firebase, this application provides an intuitive interface for creating classes, managing tasks, and monitoring student progress with AI-powered feedback.

## Table of Contents

- [Overview](#overview)
- [Features](#features)
- [Technology Stack](#technology-stack)
- [Installation](#installation)
- [Configuration](#configuration)
- [Usage](#usage)
- [Project Structure](#project-structure)
- [API Endpoints](#api-endpoints)
- [Database Schema](#database-schema)
- [Development](#development)
- [Deployment](#deployment)
- [Contributing](#contributing)

## Overview

Neuropal is a web-based application that empowers caregivers (teachers, parents, therapists) to create and manage educational content for children. The application focuses on:

- **Concept Management**: Create and organize educational concepts/classes
- **Task Management**: Design detailed tasks with scheduling and repetition patterns
- **Progress Tracking**: Monitor individual child progress across different concepts
- **AI-Powered Feedback**: Generate intelligent feedback using Google's Gemini AI
- **Real-time Updates**: Live task completion notifications and progress monitoring

## Features

### 🎯 Core Functionality

- **User Authentication**: Secure login/signup system for caregivers
- **Settings Management**: Configure caregiver contact information and preferences
- **Dashboard**: Overview of all concepts with statistics and quick actions
- **Concept Management**: Create, edit, and delete educational concepts
- **Task Creation**: Detailed task creation with timing, repetition, and break periods
- **Child Assignment**: Assign children to specific concepts for tracking
- **Progress Analytics**: Visual charts and statistics for performance tracking
- **AI Feedback**: Automated performance analysis and suggestions
- **Emergency Notifications**: Real-time alerts with location tracking

### 🎨 User Interface

- **Modern Design**: Clean, responsive interface with smooth animations
- **Mobile-First**: Fully responsive design for all device sizes
- **Interactive Elements**: Dynamic forms, real-time updates, and intuitive navigation
- **Accessibility**: Well-structured HTML with proper semantic elements

### 🔧 Technical Features

- **Real-time Updates**: Live task completion notifications
- **Data Persistence**: Firebase Firestore for reliable data storage
- **Session Management**: Secure user sessions with proper authentication
- **Error Handling**: Comprehensive error handling and user feedback
- **Form Validation**: Client and server-side validation

## Technology Stack

### Backend
- **Flask 3.1.2**: Python web framework
- **Firebase Admin SDK 7.1.0**: Database and authentication
- **Pyrebase4 4.8.0**: Firebase client library
- **Gunicorn 20.1.0**: WSGI HTTP server for production

### Frontend
- **HTML5/CSS3**: Modern web standards
- **JavaScript (ES6+)**: Interactive functionality
- **Lucide Icons**: Beautiful icon library
- **Chart.js**: Data visualization
- **Google Fonts**: Typography (Inter font family)

### Database
- **Firebase Firestore**: NoSQL document database
- **Firebase Authentication**: User management

### External Services
- **Google Gemini AI**: AI-powered feedback generation

## Installation

### Prerequisites

- Python 3.8 or higher
- pip (Python package manager)
- Firebase project with Firestore enabled
- Google Cloud Console account for Firebase credentials

### Step 1: Clone the Repository

```bash
git clone <repository-url>
cd neuropalwebapp
```

### Step 2: Create Virtual Environment

```bash
# Create virtual environment
python -m venv myenv

# Activate virtual environment
# On Windows:
myenv\Scripts\activate
# On macOS/Linux:
source myenv/bin/activate
```

### Step 3: Install Dependencies

```bash
pip install -r requirements.txt
```

### Step 4: Firebase Setup

1. Go to [Firebase Console](https://console.firebase.google.com/)
2. Create a new project or use existing one
3. Enable Firestore Database
4. Enable Authentication (Email/Password)
5. Generate service account key:
   - Go to Project Settings > Service Accounts
   - Click "Generate new private key"
   - Save the JSON file as `firebase_credentials.json` in the project root

### Step 5: Configure Environment

1. Update Firebase configuration in `app.py`:
   ```python
   pyrebase_config = {
       "apiKey": "your-api-key",
       "authDomain": "your-project.firebaseapp.com",
       "databaseURL": "https://your-project.firebaseio.com",
       "projectId": "your-project-id",
       "storageBucket": "your-project.firebasestorage.app",
       "messagingSenderId": "your-sender-id",
       "appId": "your-app-id",
       "measurementId": "your-measurement-id"
   }
   ```

2. Update Gemini API key:
   ```python
   api_key = "your-gemini-api-key"
   ```

### Step 6: Run the Application

```bash
# Development mode
python app.py

# Or using WSGI server
python wsgi.py
```

The application will be available at `http://localhost:5000`

## Configuration

### Environment Variables

Create a `.env` file for sensitive configuration:

```env
FLASK_SECRET_KEY=your-secret-key
FIREBASE_PROJECT_ID=your-project-id
GEMINI_API_KEY=your-gemini-api-key
```

### Firebase Security Rules

Configure Firestore security rules:

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    // Users can only access their own data
    match /users/{userId} {
      allow read, write: if request.auth != null && request.auth.uid == userId;
    }
    
    // Concepts are accessible by their creator
    match /concepts/{conceptId} {
      allow read, write: if request.auth != null && 
        resource.data.caregiver_id == request.auth.uid;
    }
  }
}
```

## Usage

### Getting Started

1. **Sign Up**: Create a caregiver account (optionally include phone number)
2. **Login**: Access the dashboard
3. **Configure Settings**: Add phone number for emergency notifications
4. **Create Concept**: Set up your first educational concept
5. **Add Tasks**: Create detailed tasks with scheduling
6. **Assign Children**: Add children to track their progress
7. **Monitor Progress**: View analytics and AI feedback

### Configuring Settings

1. Click "Settings" in the navigation bar or dashboard
2. Add your phone number for emergency notifications
3. View your account information
4. Learn about emergency notification features

The settings page allows caregivers to:
- **Add/Update Phone Number**: Configure contact information for SMS alerts
- **View Account Details**: Display email, name, and account type
- **Emergency Info**: Understand how location-based alerts work

### Creating a Concept

1. Click "Create New Class" on the dashboard
2. Enter concept name and description
3. Save to get a unique class code
4. Share the code with children for assignment

### Adding Tasks

1. Navigate to a concept
2. Go to the "Tasks" tab
3. Click "Add New Task"
4. Fill in task details:
   - Title and description
   - Start and end times
   - Repetition pattern (daily, weekly, custom)
   - Break periods (optional)
5. Save the task

### Monitoring Progress

1. View the "Analysis" tab for visual statistics
2. Check individual child progress in the "Kids" tab
3. Get AI-powered feedback for each child
4. Track completion rates and performance trends

## Project Structure

```
neuropalwebapp/
├── app.py                          # Main Flask application
├── wsgi.py                         # WSGI entry point
├── requirements.txt                # Python dependencies
├── firebase_credentials.json      # Firebase service account key
├── templates/                      # HTML templates
│   ├── base.html                  # Base template with common layout
│   ├── login.html                 # Login page
│   ├── signup.html                # Registration page
│   ├── dashboard.html             # Main dashboard
│   ├── concept.html               # Concept detail page
│   ├── create_concept.html        # Create concept form
│   ├── add_task.html              # Add task form
│   ├── edit_task.html             # Edit task form
│   └── child.html                 # Child progress page
└── myenv/                         # Virtual environment (excluded from git)
```

## API Endpoints

### Authentication
- `GET /` - Redirect to login or dashboard
- `GET/POST /login` - User login
- `GET/POST /signup` - User registration (with optional phone number)
- `GET/POST /settings` - Caregiver settings management
- `GET /logout` - User logout

### Dashboard
- `GET /dashboard` - Main dashboard view
- `GET /get_tasks` - Fetch all tasks (JSON API)

### Concept Management
- `GET/POST /create_concept` - Create new concept
- `GET/POST /concept/<concept_id>` - View/edit concept details
- `POST /concept/<concept_id>/delete_concept` - Delete concept

### Task Management
- `GET/POST /concept/<concept_id>/add_task` - Add new task
- `GET/POST /concept/<concept_id>/edit_task/<task_id>` - Edit task
- `POST /concept/<concept_id>/delete_task/<task_id>` - Delete task

### Child Management
- `GET /concept/<concept_id>/child/<child_id>` - View child progress
- `GET /concept/<concept_id>/child/<child_id>/ai_feedback` - Get AI feedback

## Database Schema

### Collections

#### Users
```json
{
  "email": "string",
  "name": "string", 
  "type": "caregiver" | "child",
  "phone_number": "string (optional)",
  "concepts": ["concept_id1", "concept_id2"]
}
```

#### Concepts
```json
{
  "name": "string",
  "description": "string",
  "code": "string (6 chars)",
  "caregiver_id": "string (user_id)"
}
```

#### Tasks (subcollection of concepts)
```json
{
  "title": "string",
  "description": "string",
  "start_time": "string (HH:MM)",
  "end_time": "string (HH:MM)",
  "repetition": "daily" | "weekly" | "custom",
  "custom_dates": ["YYYY-MM-DD"],
  "break_periods": [
    {
      "start": "string (HH:MM)",
      "end": "string (HH:MM)"
    }
  ]
}
```

#### Completions (subcollection of tasks)
```json
{
  "status": "pending" | "done",
  "timestamp": "datetime",
  "child_id": "string"
}
```

## Development

### Running in Development Mode

```bash
# Activate virtual environment
myenv\Scripts\activate  # Windows
# source myenv/bin/activate  # macOS/Linux

# Run Flask development server
python app.py
```

### Code Structure

- **app.py**: Main application logic with all routes and business logic
- **templates/**: Jinja2 templates for the frontend
- **static/**: CSS, JavaScript, and other static assets (if any)

### Adding New Features

1. **New Routes**: Add to `app.py` with proper error handling
2. **New Templates**: Create in `templates/` extending `base.html`
3. **Database Changes**: Update Firestore collections and security rules
4. **Frontend Logic**: Add JavaScript to templates as needed

### Testing

```bash
# Install testing dependencies
pip install pytest pytest-flask

# Run tests (create test files as needed)
pytest
```

## Deployment

### Using Gunicorn

```bash
# Install gunicorn
pip install gunicorn

# Run with gunicorn
gunicorn -w 4 -b 0.0.0.0:8000 wsgi:app
```

### Environment Variables for Production

```bash
export FLASK_ENV=production
export FLASK_SECRET_KEY=your-production-secret-key
export FIREBASE_PROJECT_ID=your-project-id
export GEMINI_API_KEY=your-gemini-api-key
```

### Firebase Hosting (Optional)

```bash
# Install Firebase CLI
npm install -g firebase-tools

# Initialize Firebase hosting
firebase init hosting

# Deploy
firebase deploy
```

## Security Considerations

1. **API Keys**: Never commit API keys to version control
2. **Firebase Rules**: Implement proper security rules
3. **Input Validation**: Validate all user inputs
4. **HTTPS**: Use HTTPS in production
5. **Session Security**: Use secure session cookies

## Troubleshooting

### Common Issues

1. **Firebase Connection Error**:
   - Check `firebase_credentials.json` file
   - Verify Firebase project configuration
   - Ensure Firestore is enabled

2. **Authentication Issues**:
   - Check Firebase Auth configuration
   - Verify user type restrictions
   - Check session management

3. **AI Feedback Not Working**:
   - Verify Gemini API key
   - Check API quota limits
   - Review error logs

### Debug Mode

```python
# In app.py, set debug mode
app.debug = True
```

## Contributing

1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Add tests if applicable
5. Submit a pull request

## License

This project is licensed under the MIT License - see the LICENSE file for details.

## Support

For support and questions:
- Create an issue in the repository
- Check the troubleshooting section
- Review Firebase and Flask documentation

---

**Note**: This application is designed for educational and caregiving purposes. Ensure compliance with local data protection regulations when handling children's data.
