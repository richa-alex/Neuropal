import os
import random
import string
import requests
from flask import Flask, render_template, request, redirect, url_for, session, flash, jsonify
import pyrebase
import firebase_admin
from firebase_admin import credentials, firestore
import json
import re
from datetime import datetime, timedelta
from collections import defaultdict
import pytz

# Time format conversion helpers
def convert_24_to_12_hour(time_24):
    """Convert 24-hour format (HH:MM) to 12-hour format (H:MM AM/PM)"""
    if not time_24:
        return ""
    try:
        time_obj = datetime.strptime(time_24, '%H:%M')
        return time_obj.strftime('%I:%M %p').lstrip('0')
    except:
        return time_24

def convert_12_to_24_hour(time_12):
    """Convert 12-hour format (H:MM AM/PM) to 24-hour format (HH:MM)"""
    if not time_12:
        return ""
    try:
        time_obj = datetime.strptime(time_12, '%I:%M %p')
        return time_obj.strftime('%H:%M')
    except:
        return time_12

def format_time_for_display(time_24):
    """Format time for display in templates"""
    return convert_24_to_12_hour(time_24)


# Caregiver Notification Cache Management
def load_caregiver_cache(caregiver_id):
    """Load caregiver notification cache from JSON file"""
    cache_file = 'caregiver.json'
    
    try:
        if os.path.exists(cache_file):
            with open(cache_file, 'r') as f:
                cache_data = json.load(f)
                
            # Check if this is for the current caregiver
            if cache_data.get('caregiver_id') == caregiver_id:
                # Convert sets back from lists
                cache_data['seen_notifications'] = set(cache_data.get('seen_notifications', []))
                cache_data['seen_emergencies'] = set(cache_data.get('seen_emergencies', []))
                return cache_data
    except Exception as e:
        print(f"Error loading caregiver cache: {e}")
    
    # Return new cache for this caregiver
    return {
        'caregiver_id': caregiver_id,
        'seen_notifications': set(),
        'seen_emergencies': set(),
        'last_updated': datetime.now().isoformat()
    }

def save_caregiver_cache(caregiver_id, cache_data):
    """Save caregiver notification cache to JSON file"""
    cache_file = 'caregiver.json'
    
    try:
        # Convert sets to lists for JSON serialization
        cache_to_save = {
            'caregiver_id': caregiver_id,
            'seen_notifications': list(cache_data.get('seen_notifications', set())),
            'seen_emergencies': list(cache_data.get('seen_emergencies', set())),
            'last_updated': datetime.now().isoformat()
        }
        
        with open(cache_file, 'w') as f:
            json.dump(cache_to_save, f, indent=2)
            
    except Exception as e:
        print(f"Error saving caregiver cache: {e}")


# Pyrebase Config
pyrebase_config = {
    "apiKey": "AIzaSyCLvj76dTgyPZdbTVF8GkvGQLQTJG9cL6w",
    "authDomain": "neuropal-a74ed.firebaseapp.com",
    "databaseURL": "https://neuropal-a74ed.firebaseio.com",
    "projectId": "neuropal-a74ed",
    "storageBucket": "neuropal-a74ed.firebasestorage.app",
    "messagingSenderId": "646826075429",
    "appId": "1:646826075429:web:44ba20d00cb7ebdbcde6cc",
    "measurementId": "G-YWKD4N74XE"
}
api_key = "AIzaSyCR0FET4QiiNXhJX78pGDmEDD2qgDloV_A"

pb = pyrebase.initialize_app(pyrebase_config)
pb_auth = pb.auth()

# Firebase Admin
cred = credentials.Certificate("firebase_credentials.json")
firebase_admin.initialize_app(cred)
db = firestore.client()

# Flask
app = Flask(__name__)
app.secret_key = "supersecretkey"

# Add helper functions to Jinja2 context
app.jinja_env.globals.update(
    format_time_for_display=format_time_for_display,
    convert_24_to_12_hour=convert_24_to_12_hour
)

def generate_unique_code(length=6):
    return ''.join(random.choices(string.ascii_uppercase + string.digits, k=length))

@app.route('/')
def index():
    if 'user' in session:
        return redirect(url_for('dashboard'))
    return redirect(url_for('login'))

@app.route('/signup', methods=['GET', 'POST'])
def signup():
    if request.method == 'POST':
        email = request.form['email']
        password = request.form['password']
        name = request.form['name']
        user_type = request.form['type']
        phone_number = request.form.get('phone_number', '').strip()

        if user_type != 'caregiver':
            flash("Only caregivers can sign up here.", 'danger')
            return render_template("signup.html")

        # Basic phone number validation if provided
        if phone_number and not phone_number.replace('+', '').replace('-', '').replace(' ', '').replace('(', '').replace(')', '').isdigit():
            flash("Please enter a valid phone number or leave it empty", 'danger')
            return render_template("signup.html")

        try:
            user = pb_auth.create_user_with_email_and_password(email, password)
            uid = user['localId']
            user_data = {
                'email': email,
                'name': name,
                'type': user_type
            }
            
            # Add phone number if provided
            if phone_number:
                user_data['phone_number'] = phone_number
                
            db.collection('users').document(uid).set(user_data)
            flash("Signup successful! Please login.", 'success')
            return redirect(url_for("login"))
        except Exception as e:
            flash("Error: " + str(e), 'danger')
    return render_template("signup.html")

@app.route('/login', methods=['GET', 'POST'])
def login():
    if request.method == 'POST':
        email = request.form['email']
        password = request.form['password']
        try:
            user = pb_auth.sign_in_with_email_and_password(email, password)
            uid = user['localId']
            user_doc = db.collection('users').document(uid).get().to_dict()
            if not user_doc or user_doc.get("type") != "caregiver":
                flash("Invalid user type for web app.", 'danger')
                return render_template("login.html")
            session['user'] = uid
            session['type'] = user_doc["type"]
            
            # Clear notification cache if different caregiver logs in
            cache_file = 'caregiver.json'
            try:
                if os.path.exists(cache_file):
                    with open(cache_file, 'r') as f:
                        cache_data = json.load(f)
                    
                    # If cache is for a different caregiver, clear it
                    if cache_data.get('caregiver_id') != uid:
                        os.remove(cache_file)
                        print(f"Cleared notification cache for previous caregiver")
            except Exception as e:
                print(f"Error checking/clearing cache: {e}")
            
            return redirect(url_for("dashboard"))
        except Exception as e:
            flash("Login failed: " + str(e), 'danger')
    return render_template("login.html")



@app.route('/dashboard')
def dashboard():
    if 'user' not in session or session['type'] != 'caregiver':
        return redirect(url_for("login"))
    
    user_id = session['user']
    
    # Fetch concepts for the caregiver
    concepts = db.collection("concepts").where("caregiver_id", "==", user_id).stream()
    concept_list = []
    concept_ids = []
    
    for concept in concepts:
        concept_id = concept.id
        concept_data = concept.to_dict()
        concept_ids.append(concept_id)
        
        # Count tasks for this concept
        tasks = db.collection("concepts").document(concept_id).collection("tasks").stream()
        task_count = sum(1 for _ in tasks)
        
        # Count students for this concept
        students = db.collection("users").where("type", "==", "child").where("concepts", "array_contains", concept_id).stream()
        student_count = sum(1 for _ in students)
        
        concept_list.append({
            "id": concept_id,
            "name": concept_data.get("name", "Untitled"),
            "description": concept_data.get("description", ""),
            "code": concept_data.get("code", ""),
            "task_count": task_count,
            "student_count": student_count
        })
    
    # Calculate total students (unique across all concepts)
    if concept_ids:
        students = db.collection("users").where("type", "==", "child").where("concepts", "array_contains_any", concept_ids).stream()
        total_students = len(set(student.id for student in students))
    else:
        total_students = 0
    
    # Calculate total tasks across all concepts
    total_tasks = 0
    for concept_id in concept_ids:
        tasks = db.collection("concepts").document(concept_id).collection("tasks").stream()
        total_tasks += sum(1 for _ in tasks)
    
    # Calculate progress rate for today
    today = datetime.now(pytz.UTC).date()
    today_str = today.strftime('%Y-%m-%d')  # Format for comparing with completedDates
    total_completions_today = 0
    total_possible_completions = 0
    
    for concept_id in concept_ids:
        # Get all students for this concept
        task_students = db.collection("users").where("type", "==", "child").where("concepts", "array_contains", concept_id).stream()
        student_list = list(task_students)
        
        tasks = db.collection("concepts").document(concept_id).collection("tasks").stream()
        for task in tasks:
            task_id = task.id
            
            # Count possible completions (one per student assigned to the concept)
            total_possible_completions += len(student_list)
            
            # Count completions for today - check both methods for each student
            for student in student_list:
                student_id = student.id
                task_completed_today = False
                
                # Method 1: Check completions subcollection
                completions = db.collection("concepts").document(concept_id).collection("tasks").document(task_id).collection("completions").where("userId", "==", student_id).stream()
                for completion in completions:
                    completion_data = completion.to_dict()
                    completion_time = completion_data.get("completed_at")
                    try:
                        if completion_time:
                            completion_time = datetime.fromisoformat(completion_time)
                            # If no timezone info, assume it's already in local time (IST)
                            if completion_time.tzinfo is None:
                                completion_time = completion_time.replace(tzinfo=pytz.timezone('Asia/Kolkata'))
                        else:
                            completion_time = None
                    except:
                        # If parsing fails, try simple date comparison
                        if completion_time and completion_time.startswith(today_str):
                            if completion_data.get("status") == "done":
                                total_completions_today += 1
                                task_completed_today = True
                                break
                        completion_time = None
                    
                    if completion_time and completion_time.date() == today and completion_data.get("status") == "done":
                        total_completions_today += 1
                        task_completed_today = True
                        break
                
                # Method 2: If no completion found in subcollection, check user's task document
                if not task_completed_today:
                    try:
                        user_task_doc = db.collection('users').document(student_id).collection('tasks').document(task_id).get()
                        if user_task_doc.exists:
                            user_task_data = user_task_doc.to_dict()
                            
                            # Check if it's a daily task with completedDates
                            completed_dates = user_task_data.get('completedDates', [])
                            if today_str in completed_dates:
                                total_completions_today += 1
                                task_completed_today = True
                            
                            # Check if it's a one-time task marked as completed
                            elif user_task_data.get('completed', False):
                                total_completions_today += 1
                                task_completed_today = True
                    except Exception as e:
                        print(f"Error checking user task document for task {task_id}, student {student_id}: {e}")
                        continue
    
    # Calculate progress rate (avoid division by zero)
    progress_rate_today = round((total_completions_today / total_possible_completions * 100), 1) if total_possible_completions > 0 else 0
    
    return render_template(
        "dashboard.html",
        concepts=concept_list,
        total_students=total_students,
        progress_rate_today=progress_rate_today,
        total_tasks=total_tasks,
        firebase_config=json.dumps(pyrebase_config)
    )

@app.route('/get_tasks')
def get_tasks():
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401
    user_id = session['user']
    concepts = db.collection("concepts").where("caregiver_id", "==", user_id).stream()
    tasks_data = {}
    for concept in concepts:
        concept_id = concept.id
        concept_data = concept.to_dict()
        tasks_stream = db.collection('concepts').document(concept_id).collection('tasks').stream()
        tasks = []
        for task in tasks_stream:
            task_data = task.to_dict()
            task_data['task_id'] = task.id
            task_data['concept_id'] = concept_id
            task_data['concept_name'] = concept_data['name']
            completions_stream = db.collection('concepts').document(concept_id).collection('tasks').document(task.id).collection('completions').stream()
            task_data['status'] = 'pending'
            for completion in completions_stream:
                completion_data = completion.to_dict()
                if completion_data.get('status') == 'done':
                    task_data['status'] = 'done'
                    break
            tasks.append(task_data)
        tasks_data[concept_id] = tasks
    return jsonify({"tasks": tasks_data})

@app.route('/create_concept', methods=['GET', 'POST'])
def create_concept():
    if 'user' not in session or session['type'] != 'caregiver':
        return redirect(url_for("login"))
    if request.method == 'POST':
        name = request.form['name']
        description = request.form['description']
        code = generate_unique_code()
        user_id = session['user']
        db.collection("concepts").add({
            "name": name,
            "description": description,
            "code": code,
            "caregiver_id": user_id
        })
        flash(f"Concept created with code: {code}", 'success')
        return redirect(url_for("dashboard"))
    return render_template("create_concept.html")

@app.route('/concept/<concept_id>', methods=['GET', 'POST'])
def concept_detail(concept_id):
    if 'user' not in session or session['type'] != 'caregiver':
        return redirect(url_for('login'))

    concept_doc = db.collection('concepts').document(concept_id).get()
    if not concept_doc.exists:
        flash('Concept not found', 'danger')
        return redirect(url_for('dashboard'))
    concept = concept_doc.to_dict()
    concept['id'] = concept_id

    if request.method == 'POST':
        if 'update_concept' in request.form:
            name = request.form['name']
            description = request.form['description']
            db.collection('concepts').document(concept_id).update({
                'name': name,
                'description': description
            })
            flash('Concept updated', 'success')
            return redirect(url_for('concept_detail', concept_id=concept_id))
        elif 'delete_concept' in request.form:
            db.collection('concepts').document(concept_id).delete()
            flash('Concept deleted', 'success')
            return redirect(url_for('dashboard'))

    # Fetch tasks and kids
    tasks_stream = db.collection('concepts').document(concept_id).collection('tasks').stream()
    tasks = [{'id': t.id, **t.to_dict()} for t in tasks_stream]

    # Sort tasks by start_time (earliest first)
    def parse_time(time_str):
        """Parse time string to datetime.time object for sorting"""
        try:
            if time_str:
                return datetime.strptime(time_str, '%H:%M').time()
            return datetime.strptime('23:59', '%H:%M').time()  # Default to end of day if no time
        except:
            return datetime.strptime('23:59', '%H:%M').time()  # Fallback for invalid times

    tasks.sort(key=lambda task: parse_time(task.get('start_time')))

    # Add time period classification for each task
    for task in tasks:
        start_time = task.get('start_time')
        if start_time:
            try:
                hour = int(start_time.split(':')[0])
                if 6 <= hour < 12:
                    task['time_period'] = 'Morning'
                    task['time_period_class'] = 'morning'
                elif 12 <= hour < 18:
                    task['time_period'] = 'Afternoon'
                    task['time_period_class'] = 'afternoon'
                else:
                    task['time_period'] = 'Evening'
                    task['time_period_class'] = 'evening'
            except:
                task['time_period'] = 'Evening'
                task['time_period_class'] = 'evening'
        else:
            task['time_period'] = 'Evening'
            task['time_period_class'] = 'evening'

    kids_stream = db.collection('users').where('type', '==', 'child').where('concepts', 'array_contains', concept_id).stream()
    kids = [{'id': k.id, **k.to_dict()} for k in kids_stream]

    total_tasks = len(tasks)
    total_kids = len(kids)
    total_possible = total_tasks * total_kids if total_kids > 0 else 0

    # IST timezone
    ist_tz = pytz.timezone('Asia/Kolkata')
    today_ist = datetime.now(ist_tz).date()
    today_str = today_ist.strftime('%Y-%m-%d')  # Format for comparing with completedDates
    current_time_ist = datetime.now(ist_tz).time()
    current_time_str = current_time_ist.strftime('%I:%M %p').lstrip('0')

    # Count only today's completed tasks - check both completion methods
    completed_today = 0
    for task in tasks:
        for kid in kids:
            child_id = kid['id']
            task_completed_today = False
            
            # Method 1: Check completions subcollection (used by most of the app)
            completions_stream = db.collection('concepts') \
                .document(concept_id) \
                .collection('tasks') \
                .document(task['id']) \
                .collection('completions') \
                .where('userId', '==', child_id) \
                .stream()

            for c in completions_stream:
                completion_data = c.to_dict()
                completed_at = completion_data.get('completed_at')
                if isinstance(completed_at, str):
                    try:
                        completed_at = datetime.fromisoformat(completed_at)
                        # If no timezone info, assume it's already in IST (local time)
                        if completed_at.tzinfo is None:
                            completed_at = completed_at.replace(tzinfo=ist_tz)
                    except ValueError:
                        # If parsing fails, try simple date comparison
                        if completed_at.startswith(today_str):
                            completed_today += 1
                            task_completed_today = True
                            break
                        continue
                
                if completed_at and completion_data.get('status') == 'done':
                    completion_date = completed_at.date()
                    if completion_date == today_ist:
                        completed_today += 1
                        task_completed_today = True
                        break
            
            # Method 2: If no completion found in subcollection, check user's task document (used by AdultDashboardScreen)
            if not task_completed_today:
                try:
                    user_task_doc = db.collection('users').document(child_id).collection('tasks').document(task['id']).get()
                    if user_task_doc.exists:
                        user_task_data = user_task_doc.to_dict()
                        
                        # Check if it's a daily task with completedDates
                        completed_dates = user_task_data.get('completedDates', [])
                        if today_str in completed_dates:
                            completed_today += 1
                            task_completed_today = True
                        
                        # Check if it's a one-time task marked as completed
                        elif user_task_data.get('completed', False):
                            completed_today += 1
                            task_completed_today = True
                except Exception as e:
                    print(f"Error checking user task document for task {task['id']}, child {child_id}: {e}")
                    continue

    analysis_data = {
        'completed': completed_today,
        'pending': total_possible - completed_today
    }

    print(analysis_data)

    return render_template('concept.html', concept=concept, tasks=tasks, kids=kids, analysis_data=analysis_data, current_time=current_time_str)

@app.route('/concept/<concept_id>/add_task', methods=['GET', 'POST'])
def add_task(concept_id):
    if 'user' not in session or session['type'] != 'caregiver':
        return redirect(url_for("login"))
    if request.method == 'POST':
        title = request.form['title']
        description = request.form['description']
        start_time = request.form['start_time']
        end_time = request.form['end_time']
        repetition = request.form['repetition']
        custom_dates = request.form.get('custom_dates', '').split(',') if repetition == 'custom' else []
        break_periods = []
        i = 1
        while f'break_start{i}' in request.form:
            break_periods.append({
                'start': request.form[f'break_start{i}'],
                'end': request.form[f'break_end{i}']
            })
            i += 1
        db.collection('concepts').document(concept_id).collection('tasks').add({
            'title': title,
            'description': description,
            'start_time': start_time,
            'end_time': end_time,
            'break_periods': break_periods,
            'repetition': repetition,
            'custom_dates': custom_dates
        })
        flash("Task added successfully!", 'success')
        return redirect(url_for("concept_detail", concept_id=concept_id) + "#tasks")
    return render_template("add_task.html", concept_id=concept_id)

@app.route('/concept/<concept_id>/edit_task/<task_id>', methods=['GET', 'POST'])
def edit_task(concept_id, task_id):
    if 'user' not in session or session['type'] != 'caregiver':
        return redirect(url_for('login'))
    task_doc = db.collection('concepts').document(concept_id).collection('tasks').document(task_id).get()
    if not task_doc.exists:
        flash('Task not found', 'danger')
        return redirect(url_for('concept_detail', concept_id=concept_id))
    task = task_doc.to_dict()
    task['id'] = task_id
    task['custom_dates'] = ','.join(task.get('custom_dates', []))

    if request.method == 'POST':
        title = request.form['title']
        description = request.form['description']
        start_time = request.form['start_time']
        end_time = request.form['end_time']
        repetition = request.form['repetition']
        custom_dates = request.form.get('custom_dates', '').split(',') if repetition == 'custom' else []
        break_periods = []
        i = 1
        while f'break_start{i}' in request.form:
            break_periods.append({
                'start': request.form[f'break_start{i}'],
                'end': request.form[f'break_end{i}']
            })
            i += 1
        db.collection('concepts').document(concept_id).collection('tasks').document(task_id).update({
            'title': title,
            'description': description,
            'start_time': start_time,
            'end_time': end_time,
            'break_periods': break_periods,
            'repetition': repetition,
            'custom_dates': custom_dates
        })
        flash('Task updated successfully!', 'success')
        return redirect(url_for('concept_detail', concept_id=concept_id) + "#tasks")
    return render_template('edit_task.html', concept_id=concept_id, task=task)

@app.route('/concept/<concept_id>/delete_task/<task_id>', methods=['POST'])
def delete_task(concept_id, task_id):
    if 'user' not in session or session['type'] != 'caregiver':
        return redirect(url_for('login'))
    db.collection('concepts').document(concept_id).collection('tasks').document(task_id).delete()
    flash('Task deleted successfully!', 'success')
    return redirect(url_for('concept_detail', concept_id=concept_id) + "#tasks")


@app.route('/concept/<concept_id>/remove_child', methods=['POST'])
def remove_child_from_concept(concept_id):
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({'success': False, 'error': 'Unauthorized'}), 401
    
    try:
        data = request.get_json()
        child_id = data.get('child_id')
        
        if not child_id:
            return jsonify({'success': False, 'error': 'Child ID is required'}), 400
        
        # Verify the concept belongs to the current caregiver
        concept_doc = db.collection('concepts').document(concept_id).get()
        if not concept_doc.exists:
            return jsonify({'success': False, 'error': 'Concept not found'}), 404
            
        concept_data = concept_doc.to_dict()
        if concept_data.get('caregiver_id') != session['user']:
            return jsonify({'success': False, 'error': 'Unauthorized to modify this concept'}), 403
        
        # Get the child's current concepts
        child_doc = db.collection('users').document(child_id).get()
        if not child_doc.exists:
            return jsonify({'success': False, 'error': 'Child not found'}), 404
            
        child_data = child_doc.to_dict()
        current_concepts = child_data.get('concepts', [])
        
        # Remove the concept from the child's concepts array
        if concept_id in current_concepts:
            updated_concepts = [c for c in current_concepts if c != concept_id]
            db.collection('users').document(child_id).update({
                'concepts': updated_concepts
            })
            
            return jsonify({
                'success': True, 
                'message': f'Child removed from concept successfully'
            })
        else:
            return jsonify({'success': False, 'error': 'Child is not assigned to this concept'}), 400
            
    except Exception as e:
        return jsonify({'success': False, 'error': str(e)}), 500


@app.route('/concept/<concept_id>/child/<child_id>')
def child_detail(concept_id, child_id):
    if 'user' not in session or session['type'] != 'caregiver':
        return redirect(url_for('login'))
    
    # Fetch child data
    child_doc = db.collection('users').document(child_id).get()
    if not child_doc.exists:
        flash('Child not found', 'danger')
        return redirect(url_for('concept_detail', concept_id=concept_id))
    child = child_doc.to_dict()
    child['id'] = child_id

    # Initialize variables
    ist_tz = pytz.timezone('Asia/Kolkata')
    today = datetime.now(ist_tz).date()
    today_str = today.strftime('%Y-%m-%d')  # Format for comparing with completedDates
    tasks = []
    completed_today = 0
    completions_by_time = defaultdict(int)  # For best performance
    task_completion_counts = defaultdict(lambda: {'completed': 0, 'total': 0})  # For improvement area
    daily_completions = set()  # For streak calculation
    weekly_completions = [0] * 7  # For weekly progress trend (Sun-Sat)
    all_completions = []  # For activity timeline

    # Determine the start of the current week (Sunday)
    days_since_sunday = today.weekday() + 1  # weekday() is 0=Mon, 6=Sun, so +1 makes Sun=0
    week_start = today - timedelta(days=days_since_sunday)
    week_dates = [week_start + timedelta(days=i) for i in range(7)]  # Sun to Sat

    # Fetch tasks and check completions
    tasks_stream = db.collection('concepts').document(concept_id).collection('tasks').stream()
    for t in tasks_stream:
        task_data = t.to_dict()
        task_data['id'] = t.id
        task_data['completion_type'] = None  # Default to None
        
        # Check completion for today - try both methods
        status = 'pending'
        completion_found = False
        
        # Method 1: Check completions subcollection (used by most of the app)
        completions_stream = db.collection('concepts').document(concept_id).collection('tasks').document(t.id).collection('completions').where('userId', '==', child_id).stream()
        for completion_doc in completions_stream:
            if completion_doc.exists:
                completion_data = completion_doc.to_dict()
                if completion_data.get('status') == 'done':
                    completed_at = completion_data.get('completed_at')
                    if isinstance(completed_at, str):
                        try:
                            # Parse the datetime string
                            completed_at = datetime.fromisoformat(completed_at)
                            # If no timezone info, assume it's already in IST (local time)
                            if completed_at.tzinfo is None:
                                completed_at = completed_at.replace(tzinfo=ist_tz)
                        except ValueError:
                            # If parsing fails, try simple date comparison
                            if completed_at.startswith(today_str):
                                status = 'completed'
                                completed_today += 1
                                task_data['completion_type'] = completion_data.get('completion_type', 'ontime')
                                completion_found = True
                                print("Completed today (string match):", task_data['title'], completed_at)
                            continue
                    
                    if completed_at:
                        completion_date = completed_at.date()
                        
                        # Add to all completions for timeline
                        all_completions.append({
                            'task_title': task_data.get('title', 'Unknown Task'),
                            'task_description': task_data.get('description', 'No description provided'),
                            'completed_at': completed_at,
                            'completion_type': completion_data.get('completion_type', 'ontime')
                        })
                        
                        # Check if completion is for today (more flexible date comparison)
                        if completion_date == today:
                            status = 'completed'
                            completed_today += 1
                            task_data['completion_type'] = completion_data.get('completion_type', 'ontime')
                            completion_found = True
                            print("Completed today (subcollection):", task_data['title'], completed_at, task_data['completion_type'])
                        
                        # Time-of-day analysis for best performance
                        hour = completed_at.hour
                        if 5 <= hour < 12:
                            period = 'morning'
                        elif 12 <= hour < 17:
                            period = 'afternoon'
                        elif 17 <= hour < 21:
                            period = 'evening'
                        else:
                            period = 'night'
                        completions_by_time[period] += 1
                        
                        # Add date to daily completions for streak
                        daily_completions.add(completion_date)
                        
                        # Count completions for the current week
                        if week_start <= completion_date <= week_start + timedelta(days=6):
                            day_index = (completion_date - week_start).days
                            weekly_completions[day_index] += 1
                    break  # Found a completion, no need to check others
        
        # Method 2: If no completion found in subcollection, check user's task document (used by AdultDashboardScreen)
        if not completion_found:
            try:
                user_task_doc = db.collection('users').document(child_id).collection('tasks').document(t.id).get()
                if user_task_doc.exists:
                    user_task_data = user_task_doc.to_dict()
                    
                    # Check if it's a daily task with completedDates
                    completed_dates = user_task_data.get('completedDates', [])
                    if today_str in completed_dates:
                        status = 'completed'
                        completed_today += 1
                        task_data['completion_type'] = 'ontime'  # Default since we don't have completion_type in this structure
                        completion_found = True
                        print("Completed today (user task doc):", task_data['title'], today_str)
                        
                        # Add to timeline with estimated time (noon)
                        estimated_completion_time = datetime.combine(today, datetime.min.time().replace(hour=12)).replace(tzinfo=ist_tz)
                        all_completions.append({
                            'task_title': task_data.get('title', 'Unknown Task'),
                            'task_description': task_data.get('description', 'No description provided'),
                            'completed_at': estimated_completion_time,
                            'completion_type': 'ontime'
                        })
                        
                        # Add to performance tracking
                        completions_by_time['afternoon'] += 1
                        daily_completions.add(today)
                        
                        # Count for current week
                        if week_start <= today <= week_start + timedelta(days=6):
                            day_index = (today - week_start).days
                            weekly_completions[day_index] += 1
                    
                    # Check if it's a one-time task marked as completed
                    elif user_task_data.get('completed', False):
                        status = 'completed'
                        completed_today += 1
                        task_data['completion_type'] = 'ontime'
                        completion_found = True
                        print("Completed (one-time task):", task_data['title'])
                        
                        # Add to timeline with estimated time
                        estimated_completion_time = datetime.combine(today, datetime.min.time().replace(hour=12)).replace(tzinfo=ist_tz)
                        all_completions.append({
                            'task_title': task_data.get('title', 'Unknown Task'),
                            'task_description': task_data.get('description', 'No description provided'),
                            'completed_at': estimated_completion_time,
                            'completion_type': 'ontime'
                        })
                        
                        # Add to performance tracking
                        completions_by_time['afternoon'] += 1
                        daily_completions.add(today)
                        
                        # Count for current week
                        if week_start <= today <= week_start + timedelta(days=6):
                            day_index = (today - week_start).days
                            weekly_completions[day_index] += 1
            except Exception as e:
                print(f"Error checking user task document for task {t.id}: {e}")
        
        task_data['status'] = status
        tasks.append(task_data)
        
        # Track completion status for improvement area
        task_completion_counts[task_data['title']]['total'] += 1
        if status == 'completed':
            task_completion_counts[task_data['title']]['completed'] += 1

    # Sort completions by date (most recent first)
    all_completions.sort(key=lambda x: x['completed_at'], reverse=True)

    # Calculate performance data
    total_tasks = len(tasks)
    pending_today = total_tasks - completed_today
    completion_rate = (completed_today / total_tasks * 100) if total_tasks > 0 else 0
    
    # Assign performance rating
    if completion_rate >= 80:
        performance_rating = 'Excellent'
    elif completion_rate >= 60:
        performance_rating = 'Good'
    elif completion_rate >= 40:
        performance_rating = 'Average'
    else:
        performance_rating = 'Needs Improvement'

    performance_data = {
        'completed': completed_today,
        'pending': pending_today,
        'completion_rate': round(completion_rate, 0),
        'performance_rating': performance_rating,
        'weekly_completions': weekly_completions
    }

    # Calculate best performance
    total_completions = sum(completions_by_time.values())
    best_performance = 'No completions yet'
    if total_completions > 0:
        best_period = max(completions_by_time, key=completions_by_time.get, default='morning')
        completion_rate = (completions_by_time[best_period] / total_completions * 100) if total_completions > 0 else 0
        best_performance = f"{best_period.capitalize()} tasks ({completion_rate:.0f}% completion)"

    # Calculate improvement area
    improvement_area = 'No tasks assigned yet'
    if tasks:
        max_incompletion_rate = 0
        worst_task = None
        for task_title, counts in task_completion_counts.items():
            incompletion_rate = ((counts['total'] - counts['completed']) / counts['total'] * 100) if counts['total'] > 0 else 0
            if incompletion_rate > max_incompletion_rate:
                max_incompletion_rate = incompletion_rate
                worst_task = task_title
        if worst_task:
            improvement_area = f"{worst_task} ({max_incompletion_rate:.0f}% incompletion)"

    # Calculate streak
    streak = 0
    if daily_completions:
        sorted_dates = sorted(daily_completions, reverse=True)
        current_streak = 0
        expected_date = today
        for date in sorted_dates:
            if date == expected_date:
                current_streak += 1
                expected_date -= timedelta(days=1)
            else:
                break
        streak = current_streak

    # Prepare insights data
    insights_data = {
        'best_performance': best_performance,
        'improvement_area': improvement_area,
        'streak': f"{streak} days consecutive progress" if streak > 0 else "No streak yet"
    }

    return render_template('child.html', 
                         concept_id=concept_id, 
                         child=child, 
                         tasks=tasks, 
                         performance_data=performance_data, 
                         insights_data=insights_data,
                         all_completions=all_completions)


@app.route('/concept/<concept_id>/child/<child_id>/ai_feedback')
def ai_feedback(concept_id, child_id):
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401

    child_doc = db.collection('users').document(child_id).get()
    if not child_doc.exists:
        return jsonify({"error": "Child not found"}), 404
    child = child_doc.to_dict()

    tasks_stream = db.collection('concepts').document(concept_id).collection('tasks').stream()
    completed_tasks = []
    pending_tasks = []
    for t in tasks_stream:
        task_data = t.to_dict()
        # Query completions using userId field instead of document ID
        completions_stream = db.collection('concepts').document(concept_id).collection('tasks').document(t.id).collection('completions').where('userId', '==', child_id).stream()
        status = 'pending'
        for completion_doc in completions_stream:
            completion_data = completion_doc.to_dict()
            if completion_data.get('status') == 'done':
                status = 'done'
                break
        
        if status == 'done':
            completed_tasks.append(task_data.get('title', 'Untitled Task'))
        else:
            pending_tasks.append(task_data.get('title', 'Untitled Task'))

    total_tasks = len(completed_tasks) + len(pending_tasks)
    completion_rate = (len(completed_tasks) / total_tasks * 100) if total_tasks > 0 else 0

    prompt = f"Analyze the performance of child {child.get('name', 'Unnamed')}. Completed tasks: {', '.join(completed_tasks)}. Pending tasks: {', '.join(pending_tasks)}. Completion rate: {completion_rate:.2f}%. Provide constructive feedback on how he/she is performing in SHORT BULLET POINTS."

    if not api_key:
        return jsonify({"feedback": "Gemini API key not configured."}), 500

    url = f"https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key={api_key}"
    payload = {
        "contents": [
            {
                "parts": [
                    {"text": (
                        prompt + 
                        "\n\nReturn the response strictly as JSON with the following structure:\n"
                        "{\n"
                        '  "Current_status": "<3-4 short bullet points about current status, each point on a new line starting with •>",\n'
                        '  "Suggestions": "<3-4 short bullet points about suggestions/improvements, each point on a new line starting with •>"\n'
                        "}\n\n"
                        "IMPORTANT:\n"
                        "- Keep each bullet point to ONE short sentence (max 10-12 words)\n"
                        "- Use bullet points (•) at the start of each line\n"
                        "- Be direct and concise\n"
                        "- No long paragraphs\n\n"
                        "Return ONLY valid JSON. "
                        "Do not include code fences, markdown, or extra commentary. "
                        "Output must start with { and end with }."
                    )}
                ]
            }
        ],
        "systemInstruction": {
            "parts": [
                {"text": (
                    "You are providing direct, constructive feedback on a child (or adult requiring assistance) performance in a task. "
                    "Keep the tone neutral, factual, and supportive without exaggeration or emotional filler. "
                    "Focus only on what they did well, what needs improvement, and specific next steps. "
                    "Do not use phrases like 'of course', 'wonderful job', 'lovely', or anything that sounds artificial. "
                    "Keep responses concise, clear, and practical so parents/caregivers can quickly understand the child's progress. "
                    "Always return the output strictly in valid JSON format."
                )}
            ]
        }
    }

    try:
        response = requests.post(url, json=payload)
        response.raise_for_status()
        data = response.json()
        print(data)  # Debugging

        feedback = data['candidates'][0]['content']['parts'][0]['text'].strip()

        # Remove markdown code fences safely
        feedback = re.sub(r"^```(?:json)?\s*", "", feedback)
        feedback = re.sub(r"\s*```$", "", feedback)

        print("Cleaned feedback:", feedback)

        feedback_dict = json.loads(feedback)  # now should succeed
        return jsonify(feedback_dict)
    except Exception as e:
        print(e)
        return jsonify({"error": f"Error getting AI feedback: {str(e)}"}), 500

@app.route('/concept/<concept_id>/child/<child_id>/health_data')
def child_health_data(concept_id, child_id):
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401
    
    try:
        # Get today's date
        today = datetime.now().strftime('%Y-%m-%d')
        
        # Get health records for today
        health_ref = db.collection('health_data')
        health_query = health_ref.where('userId', '==', child_id).order_by('timestamp', direction=firestore.Query.DESCENDING).limit(50)
        health_docs = health_query.stream()
        
        health_records = []
        for doc in health_docs:
            record = doc.to_dict()
            record['id'] = doc.id
            
            # Filter for today's records
            record_date = record.get('timestamp', '')[:10]  # Get YYYY-MM-DD part
            if record_date == today:
                health_records.append(record)
        
        # Get tasks for correlation
        tasks_ref = db.collection('concepts').document(concept_id).collection('tasks')
        tasks = tasks_ref.stream()
        
        task_data = []
        for task in tasks:
            task_dict = task.to_dict()
            task_dict['id'] = task.id
            
            # Check if task is for today
            repetition = task_dict.get('repetition', 'none')
            custom_dates = task_dict.get('custom_dates', [])
            
            if repetition == 'daily' or today in custom_dates:
                task_data.append(task_dict)
        
        return jsonify({
            'health_records': health_records,
            'tasks': task_data,
            'date': today
        })
        
    except Exception as e:
        print(f"Error in child_health_data: {str(e)}")
        return jsonify({"error": str(e)}), 500

@app.route('/get_all_notifications')
def get_all_notifications():
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401
    
    user_id = session['user']
    current_time = datetime.now(pytz.UTC)
    ten_seconds_ago = current_time - timedelta(seconds=10)
    
    # Load or create caregiver notification cache
    caregiver_cache = load_caregiver_cache(user_id)
    
    # Get caregiver's concepts
    concepts = db.collection("concepts").where("caregiver_id", "==", user_id).stream()
    concept_ids = []
    concept_data_map = {}
    
    for concept in concepts:
        concept_id = concept.id
        concept_data = concept.to_dict()
        concept_ids.append(concept_id)
        concept_data_map[concept_id] = concept_data
    
    # Initialize response
    response_data = {
        "task_notifications": [],
        "emergency_alerts": []
    }
    
    if not concept_ids:
        return jsonify(response_data)
    
    # Get children assigned to caregiver's concepts
    children = db.collection("users").where("type", "==", "child").where("concepts", "array_contains_any", concept_ids).stream()
    child_ids = []
    child_data_map = {}
    
    for child in children:
        child_id = child.id
        child_data = child.to_dict()
        child_ids.append(child_id)
        child_data_map[child_id] = child_data
    
    # 1. Get ALL task completion notifications and filter new ones
    new_task_notifications = []
    for concept_id in concept_ids:
        concept_data = concept_data_map[concept_id]
        
        # Get all tasks for this concept
        tasks = db.collection("concepts").document(concept_id).collection("tasks").stream()
        
        for task in tasks:
            task_id = task.id
            task_data = task.to_dict()
            
            # Get ALL completions for this task
            completions = db.collection("concepts").document(concept_id).collection("tasks").document(task_id).collection("completions").stream()
            
            for completion in completions:
                completion_data = completion.to_dict()
                child_id = completion_data.get('userId')
                
                if completion_data.get('status') == 'done' and child_id:
                    completed_at_str = completion_data.get('completed_at')
                    
                    # Create unique notification ID
                    notification_id = f"task_{concept_id}_{task_id}_{child_id}_{completion.id}"
                    
                    # Check if this notification is new (not in cache)
                    if notification_id not in caregiver_cache.get('seen_notifications', set()):
                        try:
                            if completed_at_str:
                                # Handle different datetime formats
                                if isinstance(completed_at_str, str):
                                    try:
                                        completed_at = datetime.fromisoformat(completed_at_str.replace('Z', '+00:00'))
                                    except ValueError:
                                        # Try parsing as timestamp
                                        try:
                                            timestamp = float(completed_at_str)
                                            completed_at = datetime.fromtimestamp(timestamp, tz=pytz.UTC)
                                        except ValueError:
                                            continue
                                else:
                                    continue
                                
                                # Ensure timezone awareness
                                if completed_at.tzinfo is None:
                                    completed_at = completed_at.replace(tzinfo=pytz.UTC)
                                
                                # Only show notifications from last 10 seconds (new ones)
                                if completed_at >= ten_seconds_ago:
                                    child_name = child_data_map.get(child_id, {}).get('name', 'Unknown')
                                    completion_type = completion_data.get('completion_type', 'ontime')
                                    
                                    notification = {
                                        'id': notification_id,
                                        'child_name': child_name,
                                        'task_title': task_data.get('title', 'Unknown Task'),
                                        'concept_name': concept_data.get('name', 'Unknown Concept'),
                                        'completion_type': completion_type,
                                        'completed_at': completed_at_str,
                                        'timestamp': completed_at_str
                                    }
                                    
                                    new_task_notifications.append(notification)
                                    response_data["task_notifications"].append(notification)
                                    
                                    # Add to cache
                                    caregiver_cache['seen_notifications'].add(notification_id)
                        except Exception as e:
                            # Skip invalid completion records
                            continue
    
    # 2. Get ALL emergency alerts and filter new ones
    new_emergency_alerts = []
    for child_id in child_ids:
        location_doc = db.collection("locations").document(child_id).get()
        if location_doc.exists:
            location_data = location_doc.to_dict()
            
            # Check if it's an emergency
            if location_data.get('emergency', False):
                timestamp = location_data.get('timestamp')
                
                # Create unique emergency ID
                emergency_id = f"emergency_{child_id}_{timestamp}"
                
                # Check if this emergency is new (not in cache)
                if emergency_id not in caregiver_cache.get('seen_emergencies', set()):
                    try:
                        # Handle timestamp (usually in milliseconds)
                        if isinstance(timestamp, (int, float)):
                            if timestamp > 1000000000000:  # Milliseconds
                                emergency_time = datetime.fromtimestamp(timestamp / 1000, tz=pytz.UTC)
                            else:  # Seconds
                                emergency_time = datetime.fromtimestamp(timestamp, tz=pytz.UTC)
                        else:
                            continue
                        
                        # Only show emergencies from last 10 seconds (new ones)
                        if emergency_time >= ten_seconds_ago:
                            child_name = child_data_map.get(child_id, {}).get('name', 'Unknown')
                            
                            emergency = {
                                'id': emergency_id,
                                'child_id': child_id,
                                'child_name': child_name,
                                'latitude': location_data.get('latitude'),
                                'longitude': location_data.get('longitude'),
                                'accuracy': location_data.get('accuracy'),
                                'timestamp': timestamp,
                                'source': location_data.get('source', 'unknown'),
                                'confidence': location_data.get('confidence', 'Unknown')
                            }
                            
                            new_emergency_alerts.append(emergency)
                            response_data["emergency_alerts"].append(emergency)
                            
                            # Add to cache
                            caregiver_cache['seen_emergencies'].add(emergency_id)
                    except Exception as e:
                        # Skip invalid emergency records
                        continue
    
    # Update cache with new notifications
    if new_task_notifications or new_emergency_alerts:
        save_caregiver_cache(user_id, caregiver_cache)
    
    # Sort notifications by timestamp (most recent first)
    response_data["task_notifications"].sort(key=lambda x: x.get('timestamp', ''), reverse=True)
    response_data["emergency_alerts"].sort(key=lambda x: x.get('timestamp', 0), reverse=True)
    
    return jsonify(response_data)

@app.route('/clear_notification_cache', methods=['POST'])
def clear_notification_cache():
    """Clear the caregiver notification cache (useful when switching caregivers)"""
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401
    
    try:
        cache_file = 'caregiver.json'
        if os.path.exists(cache_file):
            os.remove(cache_file)
        return jsonify({"success": True, "message": "Notification cache cleared"})
    except Exception as e:
        return jsonify({"error": str(e)}), 500

@app.route('/get_notifications')
def get_notifications():
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401
    
    user_id = session['user']
    concepts = db.collection("concepts").where("caregiver_id", "==", user_id).stream()
    notifications = []
    
    for concept in concepts:
        concept_id = concept.id
        concept_data = concept.to_dict()
        
        # Get all tasks for this concept
        tasks = db.collection("concepts").document(concept_id).collection("tasks").stream()
        
        for task in tasks:
            task_id = task.id
            task_data = task.to_dict()
            
            # Get all completions for this task
            completions = db.collection("concepts").document(concept_id).collection("tasks").document(task_id).collection("completions").stream()
            
            for completion in completions:
                completion_data = completion.to_dict()
                child_id = completion_data.get('userId')  # Get child_id from the userId field
                
                if completion_data.get('status') == 'done' and child_id:
                    # Get child name
                    child_doc = db.collection('users').document(child_id).get()
                    child_name = child_doc.to_dict().get('name', 'Unknown') if child_doc.exists else 'Unknown'
                    
                    completed_at = completion_data.get('completed_at')
                    completion_type = completion_data.get('completion_type', 'ontime')
                    
                    notifications.append({
                        'id': f"{concept_id}_{task_id}_{child_id}",
                        'child_name': child_name,
                        'task_title': task_data.get('title', 'Unknown Task'),
                        'concept_name': concept_data.get('name', 'Unknown Concept'),
                        'completion_type': completion_type,
                        'completed_at': completed_at,
                        'timestamp': completed_at
                    })
    
    # Sort by timestamp (most recent first)
    notifications.sort(key=lambda x: x.get('timestamp', ''), reverse=True)
    
    return jsonify({"notifications": notifications})

@app.route('/get_locations')
def get_locations():
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401
    
    user_id = session['user']
    concepts = db.collection("concepts").where("caregiver_id", "==", user_id).stream()
    concept_ids = [concept.id for concept in concepts]
    
    if not concept_ids:
        return jsonify({"locations": []})
    
    # Get children assigned to caregiver's concepts
    children = db.collection("users").where("type", "==", "child").where("concepts", "array_contains_any", concept_ids).stream()
    child_ids = [child.id for child in children]
    
    locations = []
    for child_id in child_ids:
        location_doc = db.collection("locations").document(child_id).get()
        if location_doc.exists:
            location_data = location_doc.to_dict()
            child_doc = db.collection("users").document(child_id).get()
            child_name = child_doc.to_dict().get('name', 'Unknown') if child_doc.exists else 'Unknown'
            
            locations.append({
                'child_id': child_id,
                'child_name': child_name,
                'latitude': location_data.get('latitude'),
                'longitude': location_data.get('longitude'),
                'emergency': location_data.get('emergency', False),
                'timestamp': location_data.get('timestamp')
            })
    
    return jsonify({"locations": locations})

@app.route('/get_emergency_alerts')
def get_emergency_alerts():
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401
    
    user_id = session['user']
    concepts = db.collection("concepts").where("caregiver_id", "==", user_id).stream()
    concept_ids = [concept.id for concept in concepts]
    
    if not concept_ids:
        return jsonify({"emergency_alerts": []})
    
    # Get children assigned to caregiver's concepts
    children = db.collection("users").where("type", "==", "child").where("concepts", "array_contains_any", concept_ids).stream()
    child_ids = [child.id for child in children]
    
    emergency_alerts = []
    for child_id in child_ids:
        location_doc = db.collection("locations").document(child_id).get()
        if location_doc.exists:
            location_data = location_doc.to_dict()
            if location_data.get('emergency', False):
                child_doc = db.collection("users").document(child_id).get()
                child_name = child_doc.to_dict().get('name', 'Unknown') if child_doc.exists else 'Unknown'
                
                emergency_alerts.append({
                    'child_id': child_id,
                    'child_name': child_name,
                    'latitude': location_data.get('latitude'),
                    'longitude': location_data.get('longitude'),
                    'accuracy': location_data.get('accuracy'),
                    'timestamp': location_data.get('timestamp'),
                    'source': location_data.get('source', 'unknown')
                })
    
    return jsonify({"emergency_alerts": emergency_alerts})

@app.route('/test_emergency_with_gps', methods=['POST'])
def test_emergency_with_gps():
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401
    
    try:
        # Create a test emergency location record with GPS coordinates
        test_data = {
            'userId': 'BDl7TNChmYdqSWdd1a3q1ySC2YH2',
            'emergency': True,
            'timestamp': int(datetime.now().timestamp() * 1000),
            'source': 'webapp_test',
            'latitude': 40.7128,  # New York coordinates for testing
            'longitude': -74.0060,
            'accuracy': 10.0
        }
        
        db.collection('locations').document('BDl7TNChmYdqSWdd1a3q1ySC2YH2').set(test_data)
        return jsonify({"success": "Test emergency with GPS created"})
    except Exception as e:
        return jsonify({"error": str(e)}), 500

@app.route('/clear_emergency/<child_id>', methods=['POST'])
def clear_emergency(child_id):
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401
    
    try:
        # Clear the emergency flag from the location document
        location_ref = db.collection('locations').document(child_id)
        location_doc = location_ref.get()
        
        if location_doc.exists:
            location_ref.update({'emergency': False})
            return jsonify({"success": "Emergency cleared"})
        else:
            return jsonify({"error": "Location document not found"}), 404
    except Exception as e:
        return jsonify({"error": str(e)}), 500

@app.route('/debug_user_assignment')
def debug_user_assignment():
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401
    
    user_id = session['user']
    target_child_id = 'BDl7TNChmYdqSWdd1a3q1ySC2YH2'
    
    # Get caregiver's concepts
    concepts = db.collection("concepts").where("caregiver_id", "==", user_id).stream()
    concept_ids = [concept.id for concept in concepts]
    
    # Check if target child is assigned to any of these concepts
    child_doc = db.collection("users").document(target_child_id).get()
    child_data = child_doc.to_dict() if child_doc.exists else None
    
    # Check location document
    location_doc = db.collection("locations").document(target_child_id).get()
    location_data = location_doc.to_dict() if location_doc.exists else None
    
    return jsonify({
        "caregiver_id": user_id,
        "caregiver_concepts": concept_ids,
        "child_exists": child_doc.exists,
        "child_data": child_data,
        "child_assigned_concepts": child_data.get('concepts', []) if child_data else [],
        "location_exists": location_doc.exists,
        "location_data": location_data,
        "is_child_assigned": any(concept_id in child_data.get('concepts', []) for concept_id in concept_ids) if child_data else False
    })

@app.route('/get_sync_preference')
def get_sync_preference():
    """Get the caregiver's notification sync preference"""
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401
    
    try:
        user_id = session['user']
        user_doc = db.collection('users').document(user_id).get()
        
        if user_doc.exists:
            user_data = user_doc.to_dict()
            sync_enabled = user_data.get('sync_enabled', True)  # Default to True
        else:
            sync_enabled = True
            
        return jsonify({"sync_enabled": sync_enabled})
    except Exception as e:
        return jsonify({"error": str(e), "sync_enabled": True}), 500

@app.route('/update_sync_preference', methods=['POST'])
def update_sync_preference():
    """Update the caregiver's notification sync preference"""
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401
    
    try:
        data = request.get_json()
        sync_enabled = data.get('sync_enabled', True)
        user_id = session['user']
        
        # Update user document with sync preference
        user_ref = db.collection('users').document(user_id)
        user_ref.update({
            'sync_enabled': sync_enabled
        })
        
        return jsonify({"success": True, "sync_enabled": sync_enabled})
    except Exception as e:
        return jsonify({"error": str(e)}), 500

@app.route('/settings', methods=['GET', 'POST'])
def settings():
    if 'user' not in session or session['type'] != 'caregiver':
        return redirect(url_for("login"))
    
    user_id = session['user']
    
    if request.method == 'POST':
        phone_number = request.form.get('phone_number', '').strip()
        
        # Basic phone number validation
        if phone_number and not phone_number.replace('+', '').replace('-', '').replace(' ', '').replace('(', '').replace(')', '').isdigit():
            flash("Please enter a valid phone number", 'danger')
            return render_template("settings.html")
        
        try:
            # Update user document with phone number
            user_ref = db.collection('users').document(user_id)
            user_ref.update({
                'phone_number': phone_number
            })
            flash("Settings updated successfully!", 'success')
            return redirect(url_for('settings'))
        except Exception as e:
            flash(f"Error updating settings: {str(e)}", 'danger')
    
    # Get current user data
    try:
        user_doc = db.collection('users').document(user_id).get()
        user_data = user_doc.to_dict() if user_doc.exists else {}
        
        # Get sync preference (default to True if not set)
        sync_enabled = user_data.get('sync_enabled', True)
    except Exception as e:
        user_data = {}
        sync_enabled = True
        flash(f"Error loading settings: {str(e)}", 'danger')
    
    return render_template("settings.html", user_data=user_data, sync_enabled=sync_enabled)

@app.route('/logout')
def logout():
    session.pop('user', None)
    return redirect(url_for("login"))

if __name__ == '__main__':
    app.run(debug=True)


@app.route('/concept/<concept_id>/ai_task_suggestion')
def ai_task_suggestion(concept_id):
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401

    # Fetch tasks and their completion data
    tasks_stream = db.collection('concepts').document(concept_id).collection('tasks').stream()
    tasks_data = []
    
    # Fetch kids assigned to the concept to check for never_complete
    kids_stream = db.collection('users').where('type', '==', 'child').where('concepts', 'array_contains', concept_id).stream()
    kids = [k.id for k in kids_stream]
    total_kids = len(kids)

    for task in tasks_stream:
        task_data = task.to_dict()
        task_id = task.id
        completions_stream = db.collection('concepts').document(concept_id).collection('tasks').document(task_id).collection('completions').stream()
        
        completed_fast = 0
        completed_ontime = 0
        completed_late = 0
        never_complete = 0
        
        # Count completions by type
        completed_kids = set()
        for completion in completions_stream:
            completion_data = completion.to_dict()
            if completion_data.get('status') == 'done':
                child_id = completion_data.get('userId')  # Get child_id from userId field
                if child_id:
                    completed_kids.add(child_id)
                    completion_type = completion_data.get('completion_type', 'ontime')
                    if completion_type == 'fast':
                        completed_fast += 1
                    elif completion_type == 'ontime':
                        completed_ontime += 1
                    elif completion_type == 'late':
                        completed_late += 1
        
        # Count never_complete as kids who have no completion record
        never_complete = total_kids - len(completed_kids)
        
        tasks_data.append({
            'task_id': task_id,
            'title': task_data.get('title', 'Untitled Task'),
            'start_time': task_data.get('start_time', 'N/A'),
            'end_time': task_data.get('end_time', 'N/A'),
            'completed_fast': completed_fast,
            'completed_ontime': completed_ontime,
            'completed_late': completed_late,
            'never_complete': never_complete
        })

    if not tasks_data:
        return jsonify({"error": "No tasks found for this concept"}), 404

    # Prepare prompt for Gemini
    prompt = "Analyze the following task completion data for a concept:\n"
    for task in tasks_data:
        prompt += (
            f"Task ID: {task['task_id']}, Title: {task['title']}, Start Time: {task['start_time']}, End Time: {task['end_time']}, "
            f"Completed Fast: {task['completed_fast']}, Completed On Time: {task['completed_ontime']}, "
            f"Completed Late: {task['completed_late']}, Never Completed: {task['never_complete']}\n"
        )
    prompt += (
        "\nPick one task and suggest whether to increase or decrease its allocated time. "
        "Provide a specific new start and end time for the task (in HH:MM format). "
        "Provide a reason for the suggestion and include the task ID. "
        "Return the response strictly as JSON with the following structure:\n"
        "{\n"
        '  "task_id": "<task_id>",\n'
        '  "task_title": "<task title>",\n'
        '  "current_time": "<start_time - end_time>",\n'
        '  "new_time": "<new_start_time - new_end_time>",\n'
        '  "suggestion": "<increase or decrease>",\n'
        '  "reason": "<reason for suggestion>"\n'
        "}\n"
        "Return ONLY valid JSON. Do not include code fences, markdown, or extra commentary. "
        "Output must start with { and end with }."
    )

    if not api_key:
        return jsonify({"error": "Gemini API key not configured."}), 500

    url = f"https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key={api_key}"
    payload = {
        "contents": [
            {
                "parts": [
                    {"text": prompt}
                ]
            }
        ],
        "systemInstruction": {
            "parts": [
                {"text": (
                    "You are analyzing task completion data for a concept. "
                    "Provide a concise suggestion to either increase or decrease the time allocated for one task based on completion metrics. "
                    "Consider completed_fast, completed_ontime, completed_late, and never_complete counts. "
                    "Suggest a specific new start and end time in HH:MM format, ensuring the duration is reasonable. "
                    "Include the task ID in the response. "
                    "Keep the tone neutral, factual, and practical. "
                    "Always return the output strictly in valid JSON format."
                )}
            ]
        }
    }

    try:
        response = requests.post(url, json=payload)
        response.raise_for_status()
        data = response.json()
        
        feedback = data['candidates'][0]['content']['parts'][0]['text'].strip()
        feedback = re.sub(r"^```(?:json)?\s*", "", feedback)
        feedback = re.sub(r"\s*```$", "", feedback)
        
        feedback_dict = json.loads(feedback)
        return jsonify(feedback_dict)
    except Exception as e:
        return jsonify({"error": f"Error getting AI suggestion: {str(e)}"}), 500

@app.route('/concept/<concept_id>/accept_ai_suggestion/<task_id>', methods=['POST'])
def accept_ai_suggestion(concept_id, task_id):
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401

    # Validate request data
    try:
        data = request.get_json()
        new_start_time = data.get('new_start_time')
        new_end_time = data.get('new_end_time')
        
        if not new_start_time or not new_end_time:
            return jsonify({"error": "Missing new start or end time"}), 400
        
        # Validate time format (HH:MM)
        time_pattern = r"^\d{2}:\d{2}$"
        if not (re.match(time_pattern, new_start_time) and re.match(time_pattern, new_end_time)):
            return jsonify({"error": "Invalid time format. Use HH:MM"}), 400

    except Exception:
        return jsonify({"error": "Invalid request data"}), 400

    # Check if task exists
    task_ref = db.collection('concepts').document(concept_id).collection('tasks').document(task_id)
    task_doc = task_ref.get()
    if not task_doc.exists:
        return jsonify({"error": "Task not found"}), 404

    # Update task with new times
    try:
        task_ref.update({
            'start_time': new_start_time,
            'end_time': new_end_time
        })
        return jsonify({"success": "Task time updated successfully"})
    except Exception as e:
        return jsonify({"error": f"Error updating task: {str(e)}"}), 500


@app.route('/concept/<concept_id>/supa_ai_plan', methods=['POST'])
def supa_ai_plan(concept_id):
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401

    try:
        payload_in = request.get_json(silent=True) or {}
        user_content = payload_in.get('content', '').strip()
    except Exception:
        user_content = ''

    # Fetch tasks and their completion data
    tasks_stream = db.collection('concepts').document(concept_id).collection('tasks').stream()
    tasks_data = []

    # Fetch kids assigned to the concept to compute never_complete counts
    kids_stream = db.collection('users').where('type', '==', 'child').where('concepts', 'array_contains', concept_id).stream()
    kids = [k.id for k in kids_stream]
    total_kids = len(kids)

    for task in tasks_stream:
        task_dict = task.to_dict()
        task_id = task.id
        completions_stream = db.collection('concepts').document(concept_id).collection('tasks').document(task_id).collection('completions').stream()

        completed_fast = 0
        completed_ontime = 0
        completed_late = 0
        completed_kids = set()
        for completion in completions_stream:
            completion_data = completion.to_dict()
            if completion_data.get('status') == 'done':
                child_id = completion_data.get('userId')
                if child_id:
                    completed_kids.add(child_id)
                    ctype = completion_data.get('completion_type', 'ontime')
                    if ctype == 'fast':
                        completed_fast += 1
                    elif ctype == 'ontime':
                        completed_ontime += 1
                    elif ctype == 'late':
                        completed_late += 1

        never_complete = total_kids - len(completed_kids)

        tasks_data.append({
            'task_id': task_id,
            'title': task_dict.get('title', 'Untitled Task'),
            'description': task_dict.get('description', ''),
            'start_time': task_dict.get('start_time', 'N/A'),
            'end_time': task_dict.get('end_time', 'N/A'),
            'completed_fast': completed_fast,
            'completed_ontime': completed_ontime,
            'completed_late': completed_late,
            'never_complete': never_complete
        })

    # Build prompt for a full timetable plan
    prompt_lines = [
        "You are Supa AI, tasked with generating a full timetable and rewriting tasks for a concept.",
        "Use the task completion metrics to decide what to keep unchanged, what to update (including times and optionally titles/descriptions), and what new tasks to add if helpful.",
        "Respect HH:MM time format. Keep plan reasonable and non-overlapping if possible.",
        "Also consider the caregiver's additional notes below.",
        "\nExisting tasks and metrics:" 
    ]
    for t in tasks_data:
        prompt_lines.append(
            f"Task ID: {t['task_id']}, Title: {t['title']}, Desc: {t['description']}, Time: {t['start_time']} - {t['end_time']}, "
            f"Fast: {t['completed_fast']}, OnTime: {t['completed_ontime']}, Late: {t['completed_late']}, Never: {t['never_complete']}"
        )
    prompt_lines.append("\nCaregiver additional notes (may be empty):\n" + (user_content or "<none>"))
    prompt_lines.append(
        "\nReturn ONLY strict JSON with this structure (no markdown, no extra words):\n"
        "{\n"
        "  \"plan_summary\": \"<1-2 sentences summary>\",\n"
        "  \"changes\": [\n"
        "    {\n"
        "      \"action\": \"update|add|unchanged\",\n"
        "      \"task_id\": \"<existing task id or empty for add>\",\n"
        "      \"title\": \"<title>\",\n"
        "      \"description\": \"<short description>\",\n"
        "      \"start_time\": \"HH:MM\",\n"
        "      \"end_time\": \"HH:MM\",\n"
        "      \"reason\": \"<why this action>\"\n"
        "    }\n"
        "  ]\n"
        "}"
    )
    prompt = "\n".join(prompt_lines)

    if not api_key:
        return jsonify({"error": "Gemini API key not configured."}), 500

    url = f"https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key={api_key}"
    payload = {
        "contents": [
            {
                "parts": [
                    {"text": prompt}
                ]
            }
        ],
        "systemInstruction": {
            "parts": [
                {"text": (
                    "You rewrite a daily timetable based on performance metrics and brief caregiver notes. "
                    "Prefer minimal, sensible changes; keep tasks unchanged if already effective. No changes to Break periods."
                    "When updating, ensure time format HH:MM. Include clear reasons. "
                    "Output MUST be valid JSON only, no markdown fences."
                )}
            ]
        }
    }

    try:
        resp = requests.post(url, json=payload)
        resp.raise_for_status()
        data = resp.json()
        text = data['candidates'][0]['content']['parts'][0]['text'].strip()
        text = re.sub(r"^```(?:json)?\s*", "", text)
        text = re.sub(r"\s*```$", "", text)
        plan = json.loads(text)
        return jsonify(plan)
    except Exception as e:
        return jsonify({"error": f"Error generating Supa AI plan: {str(e)}"}), 500


@app.route('/concept/<concept_id>/supa_ai_accept', methods=['POST'])
def supa_ai_accept(concept_id):
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401

    body = request.get_json(silent=True) or {}
    changes = body.get('changes', [])
    if not isinstance(changes, list):
        return jsonify({"error": "Invalid payload: changes must be a list"}), 400

    results = {"updated": 0, "added": 0, "skipped": 0}

    for change in changes:
        try:
            action = (change.get('action') or '').lower()
            title = (change.get('title') or '').strip()
            description = (change.get('description') or '').strip()
            start_time = (change.get('start_time') or '').strip()
            end_time = (change.get('end_time') or '').strip()

            if action == 'unchanged':
                results["skipped"] += 1
                continue

            # Validate time format if provided
            time_pattern = r"^\d{2}:\d{2}$"
            if start_time and not re.match(time_pattern, start_time):
                return jsonify({"error": f"Invalid start_time: {start_time}"}), 400
            if end_time and not re.match(time_pattern, end_time):
                return jsonify({"error": f"Invalid end_time: {end_time}"}), 400

            if action == 'update':
                task_id = change.get('task_id')
                if not task_id:
                    return jsonify({"error": "Missing task_id for update"}), 400
                task_ref = db.collection('concepts').document(concept_id).collection('tasks').document(task_id)
                if not task_ref.get().exists:
                    return jsonify({"error": f"Task not found: {task_id}"}), 404
                update_fields = {}
                if title:
                    update_fields['title'] = title
                if description:
                    update_fields['description'] = description
                if start_time:
                    update_fields['start_time'] = start_time
                if end_time:
                    update_fields['end_time'] = end_time
                if update_fields:
                    task_ref.update(update_fields)
                results["updated"] += 1

            elif action == 'add':
                if not (title and start_time and end_time):
                    return jsonify({"error": "Add requires title, start_time, end_time"}), 400
                db.collection('concepts').document(concept_id).collection('tasks').add({
                    'title': title,
                    'description': description,
                    'start_time': start_time,
                    'end_time': end_time,
                    'break_periods': [],
                    'repetition': 'daily',
                    'custom_dates': []
                })
                results["added"] += 1

            else:
                results["skipped"] += 1
        except Exception:
            # Skip problematic entry without failing the whole batch
            results["skipped"] += 1

    return jsonify({"success": True, **results})


@app.route('/concept/<concept_id>/supa_chat', methods=['POST'])
def supa_chat(concept_id):
    if 'user' not in session or session['type'] != 'caregiver':
        return jsonify({"error": "Unauthorized"}), 401

    body = request.get_json(silent=True) or {}
    query = body.get('query', '').strip()
    if not query:
        return jsonify({"error": "No query provided"}), 400

    # Fetch tasks and their completion data
    tasks_stream = db.collection('concepts').document(concept_id).collection('tasks').stream()
    task_ids = [t.id for t in tasks_stream]
    tasks_data = []
    kids_stream = db.collection('users').where('type', '==', 'child').where('concepts', 'array_contains', concept_id).stream()
    kids_data = []
    total_kids = 0

    # Fetch tasks data
    for task in tasks_stream:
        task_dict = task.to_dict()
        task_id = task.id
        completions_stream = db.collection('concepts').document(concept_id).collection('tasks').document(task_id).collection('completions').stream()

        completed_fast = 0
        completed_ontime = 0
        completed_late = 0
        completed_kids = set()
        for completion in completions_stream:
            completion_data = completion.to_dict()
            if completion_data.get('status') == 'done':
                child_id = completion_data.get('userId')
                if child_id:
                    completed_kids.add(child_id)
                    ctype = completion_data.get('completion_type', 'ontime')
                    if ctype == 'fast':
                        completed_fast += 1
                    elif ctype == 'ontime':
                        completed_ontime += 1
                    elif ctype == 'late':
                        completed_late += 1

        never_complete = total_kids - len(completed_kids)

        tasks_data.append(
            f"Task ID: {task_id}, Title: {task_dict.get('title', 'Untitled')}, Desc: {task_dict.get('description', '')}, "
            f"Time: {task_dict.get('start_time', 'N/A')} - {task_dict.get('end_time', 'N/A')}, "
            f"Fast: {completed_fast}, OnTime: {completed_ontime}, Late: {completed_late}, Never: {never_complete}"
        )

    # Fetch kids data with completion summaries
    total_tasks = len(task_ids)
    for kid in kids_stream:
        kid_dict = kid.to_dict()
        kid_id = kid.id
        completed = 0
        for task_id in task_ids:
            # Query completions using userId field instead of document ID
            comp_docs = db.collection('concepts').document(concept_id).collection('tasks').document(task_id).collection('completions').where('userId', '==', kid_id).stream()
            for comp_doc in comp_docs:
                if comp_doc.to_dict().get('status') == 'done':
                    completed += 1
                    break  # Only count once per task
        kids_data.append(f"{kid_dict.get('name', 'Unnamed')}: {completed}/{total_tasks} completed")
        total_kids += 1

    # Build prompt
    prompt = "You are Supa AI, an assistant for child task management.\n"
    prompt += "Tasks:\n" + "\n".join(tasks_data) + "\n"
    prompt += "Children:\n" + "\n".join(kids_data) + "\n"
    prompt += f"User query: {query}\n"
    prompt += (
        "Provide a concise, natural, human-like response in a single paragraph, addressing the query directly. "
        "Include a brief acknowledgment of the child's progress (if relevant), explain the reasoning behind your answer, "
        "and offer one practical suggestion for improvement or next steps. "
        "Keep the tone neutral, supportive, and clear, avoiding exaggeration or overly emotional language. "
        "Return the response as plain text, without JSON or markdown formatting."
    )

    if not api_key:
        return jsonify({"error": "Gemini API key not configured."}), 500

    url = f"https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key={api_key}"
    payload = {
        "contents": [
            {
                "parts": [
                    {"text": prompt}
                ]
            }
        ],
        "systemInstruction": {
            "parts": [
                {"text": (
                    "You are Supa AI, providing factual, neutral, and practical responses based on task and child data. "
                    "Answer the query in a single, concise paragraph with a natural, human-like tone. "
                    "Acknowledge progress (if relevant), explain reasoning, and include one clear suggestion. "
                    "Return plain text only, no JSON or markdown."
                )}
            ]
        }
    }

    try:
        response = requests.post(url, json=payload)
        response.raise_for_status()
        data = response.json()
        text = data['candidates'][0]['content']['parts'][0]['text'].strip()
        text = re.sub(r"^```(?:json)?\s*", "", text)
        text = re.sub(r"\s*```$", "", text)
        return jsonify({"response": text})
    except Exception as e:
        return jsonify({"error": f"Error getting Supa response: {str(e)}"}), 500