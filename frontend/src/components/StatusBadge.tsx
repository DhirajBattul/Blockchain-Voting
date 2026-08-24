import type { ElectionStatus } from "../types/api";

const LABELS: Record<ElectionStatus, string> = {
  DRAFT: "Draft",
  ACTIVE: "Active",
  CLOSED: "Closed",
  TALLIED: "Tallied",
};

export function StatusBadge({ status }: { status: ElectionStatus }) {
  return <span className={`status-badge status-${status.toLowerCase()}`}>{LABELS[status]}</span>;
}