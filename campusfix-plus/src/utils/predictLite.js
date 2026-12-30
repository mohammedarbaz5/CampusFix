import { CATEGORY_META } from '../constants/categories';
import { DEPARTMENT_META } from '../constants/departments';

export const categoryName = code => CATEGORY_META[code]?.label ?? code;
export const departmentName = code => DEPARTMENT_META[code]?.shortLabel ?? (code === 'UNASSIGNED' ? 'Unassigned' : code);
export const dateLabel = value => new Date(value).toLocaleDateString('en-GB', {
  day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC',
});
