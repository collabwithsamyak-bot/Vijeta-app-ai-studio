# VIJETA Cloud Run Backend & Cloudflare R2 CDN Pack Architecture

## Overview
This backend service runs on **Google Cloud Run** and provides:
1. **Admin APIs**: Bulk JSON/PDF imports with dry-run duplication checks, inline content editing/deletion, AI explanation/translation enrichment via Gemini, and question report resolution.
2. **CDN Pack Builder**: Automatically compiles and gzip-compresses subject content into versioned JSON packs uploaded to **Cloudflare R2** with immutable cache headers and atomic `manifest.json` updates.
3. **Student Sync & Quiz API**: Authenticated quiz attempt submission and delta pack sync.

---

## 1. Setting Firebase Admin Custom Claim (`admin = true`)
Run the provided helper script to grant admin custom claims to your Google Sign-In email:

```bash
export GOOGLE_APPLICATION_CREDENTIALS="serviceAccountKey.json"
python3 set_admin_claim.py its4samyak@gmail.com
```

---

## 2. Deploying to Google Cloud Run
1. Build and push container to Google Artifact Registry:
   ```bash
   gcloud builds submit --tag gcr.io/YOUR_PROJECT_ID/vijeta-backend
   ```
2. Deploy to Cloud Run with environment variables:
   ```bash
   gcloud run deploy vijeta-backend \
     --image gcr.io/YOUR_PROJECT_ID/vijeta-backend \
     --platform managed \
     --region asia-south1 \
     --allow-unauthenticated \
     --set-env-vars GEMINI_API_KEY="your-gemini-key",R2_BUCKET_NAME="vijeta-packs",R2_ENDPOINT_URL="https://<account_id>.r2.cloudflarestorage.com",R2_ACCESS_KEY_ID="...",R2_SECRET_ACCESS_KEY="..."
   ```

---

## 3. Cloudflare R2 Setup
- Create an R2 bucket named `vijeta-packs`.
- Configure custom domain or public R2 bucket access URL (`https://cdn.vijeta.app`).
- Set lifecycle rules and CORS for client fetching.
