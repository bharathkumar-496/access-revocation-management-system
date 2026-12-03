const LABELS = { ACTIVE: 'Active', REVOKED: 'Revoked', NOT_GRANTED: 'Not granted' }

export default function StatusBadge({ status }) {
  return <span className={`badge badge-${status?.toLowerCase()}`}>{LABELS[status] || status}</span>
}
