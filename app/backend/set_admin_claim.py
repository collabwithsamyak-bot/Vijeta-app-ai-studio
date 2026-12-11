import sys
import firebase_admin
from firebase_admin import credentials, auth

def set_admin(email: str):
    if not firebase_admin._apps:
        firebase_admin.initialize_app()
    try:
        user = auth.get_user_by_email(email)
        auth.set_custom_user_claims(user.uid, {'admin': True})
        print(f"Successfully granted admin claim (admin=True) to {email} (UID: {user.uid})")
    except Exception as e:
        print(f"Error setting admin claim for {email}: {e}")

if __name__ == "__main__":
    if len(sys.argv) < 2:
        print("Usage: python3 set_admin_claim.py <email>")
        sys.exit(1)
    set_admin(sys.argv[1])
