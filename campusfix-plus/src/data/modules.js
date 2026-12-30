// The public catalog and portal shortcuts share this scope.
export const MODULE_CATEGORIES = {
  OPERATIONS: 'Operations',
  INTELLIGENCE: 'Intelligence',
  COMMUNITY: 'Community',
  INSIGHTS: 'Insights',
};

export const MODULES_REGISTRY = [
  {
    slug: 'complaint-management',
    name: 'Complaint Management',
    category: MODULE_CATEGORIES.OPERATIONS,
    icon: 'ClipboardList',
    status: 'Implemented',
    summary: 'Report an issue, follow its assignment and verify the repair.',
    problem: 'Students and maintenance staff need a shared record of each fault and its resolution.',
    capabilities: ['Manual and photo-assisted reporting', 'Campus locations with optional directions', 'Department and staff assignment', 'Evidence, status history, SLA tracking and notifications'],
    workflowIntegration: 'Students submit reports. Administrators assign work, staff record repairs and students verify the outcome.',
  },
  {
    slug: 'computer-vision',
    name: 'Enhanced AI Issue Detector',
    category: MODULE_CATEGORIES.INTELLIGENCE,
    icon: 'ScanEye',
    status: 'Limited availability',
    summary: 'Review annotated photos and suggested complaint details before submitting a report.',
    problem: 'An unclear photograph can make it hard to describe a fault or route a complaint.',
    capabilities: ['Photo quality and retake guidance', 'Object recognition and preliminary surface patterns', 'Numbered areas for review', 'Editable report drafts, category and priority suggestions'],
    workflowIntegration: 'Photo assistance requires the vision service. Students can edit the draft or report manually.',
  },
  {
    slug: 'duplicate-detection',
    name: 'Duplicate Complaint Detection',
    category: MODULE_CATEGORIES.INTELLIGENCE,
    icon: 'Copy',
    status: 'Limited availability',
    summary: 'Find similar open issues and follow a repair instead of filing another report.',
    problem: 'Several reports of the same fault can lead to repeated dispatches.',
    capabilities: ['Location, category and wording checks', 'Original photo comparison', 'Support and status updates', 'Administrator review and corrections'],
    workflowIntegration: 'Students can support an open report or submit a separate one. Administrators review suggested matches. Only confirmed links change incident counts.',
  },
  {
    slug: 'predict-lite',
    name: 'Predict-Lite',
    category: MODULE_CATEGORIES.INSIGHTS,
    icon: 'ChartNoAxesCombined',
    status: 'Implemented',
    summary: 'Find recurring issues, compare complaint trends and prioritize preventive inspections.',
    problem: 'A list of individual tickets can obscure repeated faults in the same location.',
    capabilities: ['Complaint trends by location and category', 'Recurring issues and maintenance priorities', 'Department insights and hotspot alerts', 'Recommendations with complaint history and review actions'],
    workflowIntegration: 'Administrators review recurring complaints and decide which inspections to schedule. Staff can view insights for their assigned maintenance department.',
  },
  {
    slug: 'campus-connect',
    name: 'Campus Connect — Lost & Found Registry',
    category: MODULE_CATEGORIES.COMMUNITY,
    icon: 'Search',
    status: 'Planned',
    summary: 'Report lost or found items, search for matches and track returns.',
    problem: 'Separate reports can make it difficult to reconnect lost belongings with their owners.',
    capabilities: ['Lost and found reports with photos', 'Item search and potential matches', 'Claims and ownership verification', 'Return tracking'],
    workflowIntegration: 'A finder would register an item and a claimant would verify ownership before collection.',
  },
  {
    slug: 'behavioural-rules',
    name: 'Behavioural Rules',
    category: MODULE_CATEGORIES.OPERATIONS,
    icon: 'ListChecks',
    status: 'Planned',
    summary: 'Configure escalation, reminders and alerts for complaints that need attention.',
    problem: 'Urgent or repeated complaints can be overlooked in a busy queue.',
    capabilities: ['SLA violation detection and escalation', 'Staff reminders and high-priority alerts', 'Repeated complaint analysis', 'Configurable rules and execution logs'],
    workflowIntegration: 'The rules would extend existing SLA tracking and notifications with configurable actions.',
  },
  {
    slug: 'analytics',
    name: 'Analytics Dashboard',
    category: MODULE_CATEGORIES.INSIGHTS,
    icon: 'BarChart3',
    status: 'Partial',
    summary: 'Review complaint statistics, resolution times and department performance.',
    problem: 'Administrators need to see where work accumulates and how quickly issues are resolved.',
    capabilities: ['Complaint and resolution counts', 'Department comparisons', 'Reopen rates', 'Resolution time distribution'],
    workflowIntegration: 'Administrators can review resolution and workload charts, then open Predict-Lite for trends, hotspots and recommended inspections.',
  },
];

export const PLANNED_MODULES = MODULES_REGISTRY.filter(mod => mod.status === 'Planned');

export function getModuleBySlug(slug) {
  const key = { 'lost-and-found': 'campus-connect', 'ai-complaint-classification': 'computer-vision' }[slug] || slug;
  return MODULES_REGISTRY.find(mod => mod.slug === key);
}
