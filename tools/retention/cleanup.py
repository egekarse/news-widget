"""Periodic deletion promised in the privacy policy (Gizlilik Politikası §9), run every three months.

- Anonymous identities older than 30 days
- Email accounts still unverified 30 days after they were created
- Accounts with no sign-in for 24 months (their Firestore document first, then the account)
- In-app feedback messages older than 12 months

Dry run by default: it only counts. Pass --apply to delete. Needs a Firebase service account key for
pulse-9353c in GOOGLE_APPLICATION_CREDENTIALS (CI: keyless via Workload Identity Federation, .github/workflows/retention.yml).
Usage: pip install firebase-admin && python tools/retention/cleanup.py [--apply]
"""
import sys
import time

import firebase_admin
from firebase_admin import auth, firestore

DAY = 86_400_000
now = int(time.time() * 1000)
apply = "--apply" in sys.argv

firebase_admin.initialize_app()
db = firestore.client()
counts = {"anonymous": 0, "unverified": 0, "inactive": 0, "feedback": 0}


def reason(user):
    created = user.user_metadata.creation_timestamp or now
    last = user.user_metadata.last_sign_in_timestamp or created
    providers = {p.provider_id for p in user.provider_data}
    if not providers and now - created > 30 * DAY:
        return "anonymous"
    if providers == {"password"} and not user.email_verified and now - created > 30 * DAY:
        return "unverified"
    if now - last > 730 * DAY:
        return "inactive"
    return None


for user in auth.list_users().iterate_all():
    why = reason(user)
    if not why:
        continue
    counts[why] += 1
    if apply:
        # Data first: an account must never outlive a failed data deletion unnoticed.
        db.collection("users").document(user.uid).delete()
        auth.delete_user(user.uid)

import datetime

cutoff = datetime.datetime.now(datetime.timezone.utc) - datetime.timedelta(days=365)
for doc in db.collection("feedback").where("at", "<", cutoff).stream():
    counts["feedback"] += 1
    if apply:
        doc.reference.delete()

print(("Deleted" if apply else "Would delete"), counts, time.strftime("%Y-%m-%d"))
