<div align="center">
<img width="1200" height="475" alt="GHBanner" src="https://ai.google.dev/static/site-assets/images/share-ais-513315318.png" />
</div>

# Run and deploy your AI Studio app

This contains everything you need to run your app locally.

View your app in AI Studio: https://ai.studio/apps/5a1a7c6d-8c5f-4592-9a47-4385dc721f05

## Run Locally

**Prerequisites:**  [Android Studio](https://developer.android.com/studio)


1. Open Android Studio
2. Select **Open** and choose the directory containing this project
3. Allow Android Studio to fix any incompatibilities as it imports the project.
4. Create a file named `.env` in the project directory and set `GEMINI_API_KEY` in that file to your Gemini API key (see `.env.example` for an example)
5. Remove this line from the app's `build.gradle.kts` file: `signingConfig = signingConfigs.getByName("debugConfig")`
6. Run the app on an emulator or physical device
7. If you have already published your app in AI Studio, please [request upload key reset](https://support.google.com/googleplay/android-developer/answer/9842756#zippy=%2Crequest-an-upload-key-reset) in Google Play Console.

## Offline-first MongoDB Atlas synchronization

The Android app keeps Room as its local working copy so the ledger remains available while the cloud service starts. A secured Node.js API in `backend/` mirrors the owner profile and ledger collections to MongoDB Atlas. Pending changes are retried by WorkManager when the API or network is unavailable. This version is designed for one phone; local edits are authoritative.

### Deploy the API to Render

1. Create a MongoDB Atlas database user with only the required database permissions and configure Atlas Network Access for the Render service's outbound IP addresses.
2. In Render, create a Blueprint from this repository and use the root `render.yaml`.
3. Before connecting the app to the API, use Settings to set the owner password to at least 8 characters. Configure the Render service secrets `MONGODB_URI`, `INITIAL_OWNER_USERNAME`, and `INITIAL_OWNER_PASSWORD` to match the app's owner login. Do not put these secrets in the Android app or commit them to source control.
4. Render generates `JWT_SECRET`. Keep it private.
5. After deployment, copy the service's HTTPS URL.

### Build the Android app with the API URL

Pass the Render service URL as a Gradle property when building:

```powershell
java -classpath gradle\wrapper\gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :app:assembleDebug -PAPI_BASE_URL=https://your-service.onrender.com/
```

The API URL is not secret. The Atlas connection string and owner password must remain on the server. Without `API_BASE_URL`, the app continues to work locally and reports that cloud sync is not configured.
