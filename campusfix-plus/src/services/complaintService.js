import api from './apiClient';
import { formatLocation, locationPayload } from '../constants/campus';
import { STATUSES } from '../constants/statuses';
import { PRIORITIES } from '../constants/priorities';

export function formatComplaint(row) {
  if (!row) return null;
  return {
    id: row.id,
    title: row.title,
    description: row.description,
    category: row.category,
    priority: row.priority || PRIORITIES.MEDIUM,
    status: row.status || STATUSES.SUBMITTED,
    location: row.location || {},
    canonical: row.confirmed_duplicate_of,
    locationLabel: formatLocation(row.location),
    reportedBy: row.reported_by,
    reportedByName: row.reported_by_name,
    reportedByEmail: row.reported_by_email,
    assignedTo: row.assigned_to,
    assignedToName: row.assigned_to_name,
    department: row.department,
    evidence: row.evidence || [],
    aiAnalysis: row.ai_analysis || null,
    timeline: row.timeline || [],
    comments: row.comments || [],
    internalNotes: row.internal_notes || [],
    rejectionReason: row.rejection_reason || null,
    resolvedAt: row.resolved_at || null,
    verifiedAt: row.verified_at || null,
    createdAt: row.created_at,
    updatedAt: row.updated_at,
  };
}

export async function getAllComplaintsRaw() {
  const { data } = await api.get('/complaints');
  return data.map(formatComplaint);
}

export async function getComplaints(filters = {}) {
  const { building, search, page = 0, size = 10, sort = 'createdAt', order = 'desc' } = filters;
  const all = await getAllComplaintsRaw();
  let list = all.filter(row =>
    ['status','priority','category','department','reportedBy','assignedTo'].every(field => {
      const value = filters[field];
      if (!value || value === 'ALL') return true;
      if (field === 'assignedTo' && value === 'UNASSIGNED') return !row.assignedTo;
      return row[field] === value;
    }));
  const field = ({ created_at: 'createdAt', updated_at: 'updatedAt' })[sort] || sort;
  list.sort((a,b) => (order === 'asc' ? 1 : -1) * String(a[field]).localeCompare(String(b[field])));

  // Client-side filtering for JSON properties (building) and fuzzy search
  if (building && building !== 'ALL') {
    list = list.filter((c) => c.location?.building === building || c.location?.buildingId === building);
  }

  if (search) {
    const q = search.toLowerCase();
    list = list.filter(
      (c) =>
        (c.title && c.title.toLowerCase().includes(q)) ||
        (c.description && c.description.toLowerCase().includes(q)) ||
        (c.id && c.id.toLowerCase().includes(q)) ||
        (c.category && c.category.toLowerCase().includes(q)) ||
        c.locationLabel.toLowerCase().includes(q)
    );
  }

  const totalElements = list.length;
  const paginated = list.slice(page * size, page * size + size);

  return {
    content: paginated,
    totalElements,
    totalPages: Math.ceil(totalElements / size) || 1,
    page,
    size,
  };
}

export async function getComplaintById(id) {
  return formatComplaint((await api.get('/complaints/' + id)).data);
}

export async function uploadEvidenceFile(file) {
  const form = new FormData();
  form.append('file',file);
  return (await api.post('/evidence',form)).data;
}

export async function checkDuplicate({ title, category, description, location }, evidence, aiAnalysis) {
  const { data } = await api.post('/complaints/check-duplicates', {
    title, category, description: description.trim(), location: locationPayload(location),
    evidence: evidence.map(item => item.key), aiAnalysis,
  });
  if (!Array.isArray(data?.matches)) throw new Error('Duplicate check unavailable.');
  return data;
}

export async function createComplaint(payload) {
  const { title, description, category, priority, department, location, aiAnalysis, evidence = [] } = payload;
  const { data } = await api.post('/complaints', {
    title, description, category, priority, department, location: locationPayload(location), aiAnalysis,
    submissionKey: payload.submissionKey, difference: payload.difference,
    evidence: evidence.map(photo => photo.key).filter(Boolean),
  });
  return formatComplaint(data);
}

export async function updateStatus(id, { status, priority, note, assignedTo, department }) {
  return formatComplaint((await api.patch('/complaints/' + id, {
    status, priority, note, assignedTo, department,
  })).data);
}

export const assignComplaint = (id, data) => updateStatus(id, { ...data, status: STATUSES.ASSIGNED });
export const setPriority = (id, { priority, note }) =>
  updateStatus(id, { priority, note: note || 'Priority adjusted to ' + priority });

export async function bulkAssign(ids, { department, assignedTo, by, role }) {
  let count = 0;
  for (const id of ids) {
    try {
      await assignComplaint(id, { department, assignedTo, by, role });
      count++;
    } catch (err) {
      console.warn(`Failed to bulk assign ${id}:`, err);
    }
  }
  return { success: true, count };
}

export const addComment = async (id, { text }) =>
  (await api.post('/complaints/' + id + '/comments', { text })).data;
export const addInternalNote = async (id, { text }) =>
  (await api.post('/complaints/' + id + '/notes', { text })).data;
