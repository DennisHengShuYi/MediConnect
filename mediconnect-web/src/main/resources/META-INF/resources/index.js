import { isSignedIn } from '/shared/app.js';

location.replace(isSignedIn() ? '/home.html' : '/user/sign-in.html');
