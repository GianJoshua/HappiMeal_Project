# HappiMeal

## App Description
HappiMeal is an intelligent Android chef assistant app designed to help users figure out what to cook based on the ingredients they already have. With HappiMeal, you can manually type ingredients, or scan them using your camera. The app uses AI to suggest highly authentic global and Filipino recipes, provides alternative ingredient substitutes when you are missing something, and adapts cooking steps dynamically.

Features include:
1. 📷 Camera Ingredient Scanning (Powered by Google ML Kit)
2. 🤖 AI Recipe Generation & Ingredient Substitutes 
3. ☁️ Cloud History Sync (Firebase Realtime Database)
4. 🌗 Dynamic Light & Dark Mode
5. 🔐 Authentication (Google, Facebook, Email/Password, Phone OTP, and Guest Mode)

## Setup Instructions

### Prerequisites
1. Android Studio: Recommended latest stable version. 
2. Minimum SDK: API 24 (Android 7.0)
3. Target SDK: API 37 
4. Java Version: Java 11

### Core Dependencies
1. AndroidX (Core, AppCompat, ConstraintLayout, CameraX)
2. Google Material Design 3
3. Firebase (Auth, Realtime Database)
4. Google ML Kit (Image Labeling)
5. Facebook Login SDK
6. OkHttp & Gson

### How to Build and Run
1. Clone this repository to your local machine.
2. Open the project in Android Studio.
3. Allow Gradle to sync and download all necessary dependencies.
4. Firebase Configuration: Ensure the google-services.json file is placed inside the app/ directory for Firebase Authentication and Database to function properly.
5. Select a connected physical Android device or an Android Emulator (API 24+).
6. Click the green Run button in the toolbar.

## Test Credentials
To easily test the application without going through the SMS verification or Social Login flows, you can use the built-in Guest Mode:
1. Simply tap the "Continue as Guest" button at the bottom of the Login Screen.

If you wish to test Cloud History Syncing and Profile features, you can use this test account:
1. Email: testuser@happimeal.com
2. Password: Password123!
(Note: Please ensure this account is created in your Firebase Auth console for the reviewer to use).

## Known Issues
1. Camera Scanner on Emulator: The camera ingredient scanner feature requires a physical device to function correctly. Standard Android Emulators may show a checkerboard or blank screen instead of a real camera feed.
2. Offline Limitations: AI Recipe Generation and Ingredient Substitutes require an active internet connection. If the device goes offline, it will fall back to rule-based substitute suggestions and basic cached history.
