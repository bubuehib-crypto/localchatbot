LOCAL CHAT - on-device AI chat, photo understanding and image generation (Android)

No internet or account is needed to USE the app. You only need the model files once.

=== 1. Build the APK (GitHub) ===
1. Create a new GitHub repo. Upload the CONTENTS of this folder.
   Windows hides ".github": if it does not upload, use Add file > Create new file,
   name it  .github/workflows/build-apk.yml  and paste the file from this zip.
2. Actions tab > "Build APK" runs by itself (5-10 min). When green, download
   the LocalChat-apk artifact, unzip, copy app-debug.apk to your phone, install it.

=== 2. Get the chat + photo model (required) ===
Hugging Face, free account: log in, open google/gemma-3n-E2B-it-litert-preview,
accept the Gemma license, download gemma-3n-E2B-it-int4.task (about 3 GB).
Copy it to your phone. In the app tap "Choose model file".

=== 3. Image generation model (optional, hardest step) ===
The app uses Google's MediaPipe Image Generator (Stable Diffusion 1.5).
On a PC, follow Google's guide to convert the weights with their convert script:
  developers.google.com/edge/mediapipe/solutions/vision/image_generator
Copy the converted output folder to your phone and tap "Choose model folder".

=== Phone requirements ===
Flagship phone, 8 GB+ RAM (Pixel 8 / Galaxy S23 or newer). Not for emulators.
Image generation takes about 15 s to several minutes per picture and is 512x512.
