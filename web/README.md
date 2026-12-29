# AgriConnect Kenya — Web & iPhone Safari App

This folder contains the browser version of **AgriConnect Kenya**, connected to the **exact same Firebase Authentication** and **exact same Firestore database** (`ai-studio-android-agriconn-6214abda-6742-491c-a87f-fc0dc6f7ca3e` in project `gen-lang-client-0041460002`) as the Android app.

No build step or bundler is required. Everything runs directly as standard ES modules so it works smoothly on iPhone Safari, Android Chrome, and desktop browsers.

## Quick Local Preview
From the project root:
```bash
npx serve web
```
Or with Python:
```bash
python3 -m http.server 8080 --directory web
```

## Deploy Live (Free HTTPS for iPhone Users)

### Option 1 — Firebase Hosting (Recommended)
`firebase.json` is already configured with `"public": "web"`. From the project root:
```bash
npm install -g firebase-tools
firebase login
firebase deploy --only hosting --project gen-lang-client-0041460002
```
Your site goes live immediately on HTTPS at:
- `https://gen-lang-client-0041460002.web.app`
- `https://gen-lang-client-0041460002.firebaseapp.com`

Both domains are authorized automatically for Google Sign-In.

### Option 2 — Drag & Drop (Netlify Drop / Cloudflare Pages)
1. Upload the `web/` folder to Netlify Drop or Cloudflare Pages.
2. In **Firebase Console → Authentication → Settings → Authorized domains**, add your new domain so Email and Google Sign-In work smoothly.

## Installing on iPhone (Safari)
Share your live HTTPS link with iPhone users and ask them to:
1. Open the link in **Safari**.
2. Tap the **Share** button (square with arrow up).
3. Tap **Add to Home Screen**.

AgriConnect Kenya then opens full-screen like a native app with its own icon.
