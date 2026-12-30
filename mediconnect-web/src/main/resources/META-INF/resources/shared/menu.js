// The menu on the left. To show your page in it, add a line here. Each person only sees the pages of their
// role. This only hides the line: your controller or servlet must still check the role itself.

export const MENU = [
  { label: 'Home', address: '/home.html', roles: ['PATIENT', 'DOCTOR', 'ADMIN'] },

  // Module 1: User Management
  {
    label: 'Doctor approvals',
    address: '/user/pending-doctors.html',
    roles: ['ADMIN'],
    about: 'Approve or reject doctors who registered.',
  },
  {
    label: 'Accounts',
    address: '/user/accounts.html',
    roles: ['ADMIN'],
    about: 'Find, deactivate and reactivate accounts, and add an admin.',
  },
  {
    label: 'Patients',
    address: '/user/patients.html',
    roles: ['ADMIN'],
    about: 'See and search every patient.',
  },
  {
    label: 'My profile',
    address: '/user/profile.html',
    roles: ['PATIENT', 'DOCTOR', 'ADMIN'],
    about: 'Change your name and contact details.',
  },

  // Module 2: Doctor Management
  {
    label: 'Find a doctor',
    address: '/doctor/find-doctors.html',
    roles: ['PATIENT'],
    about: 'Search by specialization, and see fees and working hours.',
  },
  {
    label: 'Working hours',
    address: '/doctor/working-hours.html',
    roles: ['DOCTOR'],
    about: 'Set the days and hours you are available.',
  },
  {
    label: 'Leave',
    address: '/doctor/leave.html',
    roles: ['DOCTOR'],
    about: 'Block the dates you are away.',
  },
  {
    label: 'Manage doctors',
    address: '/doctor/manage-doctors.html',
    roles: ['ADMIN'],
    about: 'Add, change and remove doctors.',
  },

  // Module 3: Appointment Management
  {
    label: 'Appointments',
    address: '/appointment/appointments.html',
    roles: ['PATIENT', 'DOCTOR'],
    about: 'Book or manage appointments and join a simulated consultation.',
  },
  {
    label: 'Notifications',
    address: '/appointment/notifications.html',
    roles: ['PATIENT'],
    about: 'Read appointment reminders and rescheduling notices.',
  },

  // Module 4: Medical Records
  {
    label: 'Medical records',
    address: '/records/records.html',
    roles: ['PATIENT', 'DOCTOR'],
    about: 'Manage allergies and view consultation records.',
  },
];
