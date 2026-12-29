import { api, openPage, showMessage } from '/shared/app.js';
await openPage('PATIENT', 'DOCTOR');
const room = document.querySelector('#room');
try {
  const token = new URLSearchParams(location.search).get('room');
  const appointments = await api('GET', '/api/appointments?status=BOOKED');
  const current = appointments.find(a => !a.needsReschedule && a.consultationLink === '/appointment/consultation.html?room=' + token);
  room.textContent = current
    ? 'Simulated consultation room with ' + current.doctorName + ' and ' + current.patientName + '. No video or audio call is started.'
    : 'This consultation is unavailable.';
} catch (problem) { showMessage(document.querySelector('main'), problem.message, 'error'); }
