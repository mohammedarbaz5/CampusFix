/**
 * navigation.js — Single source of truth for portal navigation.
 * Each role defines its dedicated links; a shared "Coming Soon Modules"
 * group is accessible to all authenticated users.
 */
import { PLANNED_MODULES } from '../data/modules';
import { DEPARTMENT_META } from './departments';
import { ROLES } from './roles';

export const STUDENT_NAV = [
  { label: 'Dashboard', href: '/student/dashboard', icon: 'LayoutDashboard' },
  { label: 'Report an Issue', href: '/student/report', icon: 'PlusCircle' },
  { label: 'Supported Complaints', href: '/student/supported', icon: 'CheckSquare' },
  { label: 'My Complaints', href: '/student/complaints', icon: 'ClipboardList' },
  { label: 'Notifications', href: '/student/notifications', icon: 'Bell' },
  { label: 'Profile', href: '/student/profile', icon: 'User' },
  { label: 'Settings', href: '/student/settings', icon: 'Settings' },
];

export const ADMIN_NAV = [
  { label: 'Dashboard', href: '/admin/dashboard', icon: 'LayoutDashboard' },
  { label: 'Complaint Management', href: '/admin/complaints', icon: 'ClipboardList' },
  { label: 'Duplicate Complaints', href: '/admin/duplicates', icon: 'CheckSquare' },
  { label: 'Department Assignment', href: '/admin/assignments', icon: 'UserCheck' },
  { label: 'Priority Management', href: '/admin/priorities', icon: 'Sliders' },
  { label: 'User Management', href: '/admin/users', icon: 'Users' },
  { label: 'Complaint History', href: '/admin/history', icon: 'History' },
  { label: 'Analytics', href: '/admin/analytics', icon: 'BarChart3' },
  { label: 'Predict-Lite', href: '/admin/predict-lite', icon: 'ChartNoAxesCombined' },
  { label: 'Notifications', href: '/admin/notifications', icon: 'Bell' },
  { label: 'Settings', href: '/admin/settings', icon: 'Settings' },
];

export const STAFF_NAV = [
  { label: 'Dashboard', href: '/staff/dashboard', icon: 'LayoutDashboard' },
  { label: 'Assigned Tasks', href: '/staff/tasks', icon: 'CheckSquare' },
  { label: 'Task History', href: '/staff/history', icon: 'History' },
  { label: 'Predict-Lite', href: '/staff/predict-lite', icon: 'ChartNoAxesCombined' },
  { label: 'Notifications', href: '/staff/notifications', icon: 'Bell' },
  { label: 'Profile', href: '/staff/profile', icon: 'User' },
];

export const COMING_SOON_MODULES_NAV = PLANNED_MODULES.map(({ name, slug }) => ({
  label: name, href: '/modules/' + slug,
}));

/**
 * Returns the navigation list matching the specified user role.
 * @param {string} role
 * @returns {Array}
 */
export function getNavForRole(role, department) {
  const portal = portalForRole(role);
  if (portal === 'staff' && !Object.hasOwn(DEPARTMENT_META, department)) return STAFF_NAV.filter(item => item.href !== '/staff/predict-lite');
  return { admin: ADMIN_NAV, staff: STAFF_NAV, student: STUDENT_NAV }[portal] || [];
}

export function portalForRole(role) {
  if (role === ROLES.ADMIN || role === 'SUPER_ADMIN') return 'admin';
  if ([ROLES.STAFF, 'MAINTENANCE_STAFF', 'DEPARTMENT_STAFF'].includes(role)) return 'staff';
  if (role === ROLES.STUDENT) return 'student';
}
