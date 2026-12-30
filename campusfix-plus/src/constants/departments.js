/**
 * Campus departments responsible for resolving complaints.
 */
export const DEPARTMENTS = {
  ELECTRICAL_DEPT: 'ELECTRICAL_DEPT',
  CIVIL_MAINTENANCE: 'CIVIL_MAINTENANCE',
  IT_SERVICES: 'IT_SERVICES',
  HOUSEKEEPING: 'HOUSEKEEPING',
  SECURITY: 'SECURITY',
  ADMIN_OFFICE: 'ADMIN_OFFICE',
};

export const DEPARTMENT_META = {
  [DEPARTMENTS.ELECTRICAL_DEPT]: {
    label: 'Electrical Department',
    shortLabel: 'Electrical',
  },
  [DEPARTMENTS.CIVIL_MAINTENANCE]: {
    label: 'Civil & Maintenance',
    shortLabel: 'Civil',
  },
  [DEPARTMENTS.IT_SERVICES]: {
    label: 'IT Services & Networking',
    shortLabel: 'IT Services',
  },
  [DEPARTMENTS.HOUSEKEEPING]: {
    label: 'Housekeeping & Cleanliness',
    shortLabel: 'Housekeeping',
  },
  [DEPARTMENTS.SECURITY]: {
    label: 'Campus Security',
    shortLabel: 'Security',
  },
  [DEPARTMENTS.ADMIN_OFFICE]: {
    label: 'Administrative Office',
    shortLabel: 'Admin',
  },
};

export const ALL_DEPARTMENTS = Object.values(DEPARTMENTS);
