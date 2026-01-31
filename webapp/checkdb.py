import firebase_admin
from firebase_admin import credentials, firestore

# Initialize Firebase Admin with your credentials
cred = credentials.Certificate("firebase_credentials.json")
firebase_admin.initialize_app(cred)

db = firestore.client()

def print_collection(collection_ref, indent=0):
    docs = collection_ref.stream()
    for doc in docs:
        print("  " * indent + f"📄 Document: {doc.id}")
        fields = doc.to_dict()
        for key, value in fields.items():
            print("  " * (indent + 1) + f"{key}: {value}")
        # Print subcollections if present
        for sub in doc.reference.collections():
            print("  " * (indent + 1) + f"📂 Subcollection: {sub.id}")
            print_collection(sub, indent + 2)

print("\nFirestore structure:\n")
for collection in db.collections():
    print(f"📂 Collection: {collection.id}")
    print_collection(collection, 1)
