import { initializeApp } from 'firebase/app';
import {
  getAuth,
  GoogleAuthProvider,
  signInWithPopup,
  createUserWithEmailAndPassword,
  signInWithEmailAndPassword,
  sendEmailVerification,
  updateProfile,
  onAuthStateChanged,
  signOut,
  sendPasswordResetEmail,
} from 'firebase/auth';

const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY,
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN,
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID,
  storageBucket: import.meta.env.VITE_FIREBASE_STORAGE_BUCKET,
  messagingSenderId: import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID,
  appId: import.meta.env.VITE_FIREBASE_APP_ID,
  measurementId: import.meta.env.VITE_FIREBASE_MEASUREMENT_ID,
};

export const isFirebaseConfigured = () =>
  Boolean(
    firebaseConfig.apiKey &&
      !firebaseConfig.apiKey.startsWith('your-') &&
      firebaseConfig.authDomain &&
      firebaseConfig.projectId
  );

let auth = null;
let googleProvider = null;

if (isFirebaseConfigured()) {
  const app = initializeApp(firebaseConfig);
  auth = getAuth(app);
  googleProvider = new GoogleAuthProvider();
  googleProvider.addScope('email');
  googleProvider.addScope('profile');
  googleProvider.setCustomParameters({
    prompt: 'select_account',
  });
}

export const checkFirebaseConfig = () => {
  const issues = [];
  if (!firebaseConfig.apiKey || firebaseConfig.apiKey.startsWith('your-')) {
    issues.push('Firebase API key is not configured');
  }
  if (!firebaseConfig.authDomain || firebaseConfig.authDomain.startsWith('your-')) {
    issues.push('Firebase authDomain is not configured');
  }
  if (!firebaseConfig.projectId || firebaseConfig.projectId.startsWith('your-')) {
    issues.push('Firebase projectId is not configured');
  }
  return issues;
};

export const signInWithGoogle = async () => {
  if (!auth || !googleProvider) {
    return { success: false, error: 'Firebase is not configured. Use email login or Demo Mode.' };
  }
  try {
    const result = await signInWithPopup(auth, googleProvider);
    const user = result.user;
    const idToken = await user.getIdToken();
    return { success: true, user, idToken };
  } catch (error) {
    let errorMessage = 'Google Sign-In failed. Please try again.';
    if (error.code === 'auth/popup-blocked') {
      errorMessage = 'Popup was blocked. Please allow popups for this site and try again.';
    } else if (error.code === 'auth/popup-closed-by-user') {
      errorMessage = 'Sign-in was cancelled. Please try again.';
    } else if (error.code === 'auth/configuration-not-found') {
      errorMessage = 'Google Sign-In is not configured. Please check Firebase settings.';
    } else if (error.code === 'auth/account-exists-with-different-credential') {
      errorMessage = 'An account already exists with different credentials. Please use a different method.';
    } else if (error.message) {
      errorMessage = `Google Sign-In failed: ${error.message}`;
    }
    return { success: false, error: errorMessage };
  }
};

export const registerWithEmailPassword = async (email, password, name) => {
  if (!auth) {
    return { success: false, unconfigured: true, error: 'Firebase is not configured.' };
  }
  try {
    const userCredential = await createUserWithEmailAndPassword(auth, email, password);
    const user = userCredential.user;
    if (name) {
      await updateProfile(user, { displayName: name });
    }
    await sendEmailVerification(user);
    return {
      success: true,
      user,
      message: 'Registration successful. Please check your email for verification.',
    };
  } catch (error) {
    return { success: false, error: error.message };
  }
};

export const loginWithEmailPassword = async (email, password) => {
  if (!auth) {
    return { success: false, unconfigured: true, error: 'Firebase is not configured.' };
  }
  try {
    const userCredential = await signInWithEmailAndPassword(auth, email, password);
    const user = userCredential.user;
    const idToken = await user.getIdToken();
    if (!user.emailVerified) {
      return { success: false, error: 'Please verify your email before logging in.' };
    }
    return { success: true, user, idToken };
  } catch (error) {
    let errorMessage = 'Login failed. Please check your credentials.';
    if (error.code === 'auth/user-not-found') {
      errorMessage = 'No account found with this email. Please register first.';
    } else if (error.code === 'auth/wrong-password' || error.code === 'auth/invalid-credential') {
      errorMessage = 'Incorrect email or password. Please try again or use "Forgot Password".';
    } else if (error.code === 'auth/invalid-email') {
      errorMessage = 'Invalid email address.';
    } else if (error.code === 'auth/user-disabled') {
      errorMessage = 'This account has been disabled. Please contact support.';
    } else if (error.code === 'auth/too-many-requests') {
      errorMessage = 'Too many failed attempts. Please try again later or reset your password.';
    } else if (error.message) {
      errorMessage = error.message;
    }
    return { success: false, error: errorMessage };
  }
};

export const resetPassword = async (email) => {
  if (!auth) {
    return { success: false, error: 'Firebase is not configured in this environment.' };
  }
  try {
    await sendPasswordResetEmail(auth, email);
    return { success: true, message: 'Password reset email sent successfully' };
  } catch (error) {
    let errorMessage = 'Failed to send password reset email';
    if (error.code === 'auth/user-not-found') {
      errorMessage = 'No account found with this email address';
    } else if (error.code === 'auth/invalid-email') {
      errorMessage = 'Invalid email address';
    } else if (error.code === 'auth/too-many-requests') {
      errorMessage = 'Too many requests. Please try again later';
    } else if (error.message) {
      errorMessage = error.message;
    }
    return { success: false, error: errorMessage };
  }
};

export const sendVerificationEmail = async (user) => {
  if (!user) {
    return { success: false, error: 'No user logged in.' };
  }
  await sendEmailVerification(user);
  return { success: true };
};

export const onAuthStateChange = (callback) => {
  if (!auth) {
    return () => {};
  }
  return onAuthStateChanged(auth, callback);
};

export const logout = async () => {
  if (!auth) {
    return { success: true };
  }
  try {
    await signOut(auth);
    return { success: true };
  } catch (error) {
    return { success: false, error: error.message };
  }
};

export const getCurrentUser = () => (auth ? auth.currentUser : null);

export const reloadUser = async () => {
  try {
    const user = auth?.currentUser;
    if (user) {
      await user.reload();
      return { success: true, user };
    }
    return { success: false, error: 'No user logged in' };
  } catch (error) {
    return { success: false, error: error.message };
  }
};

export { auth };
