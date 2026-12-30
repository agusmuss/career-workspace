import type { JobApplication } from '../types'

type ApplicationTableProps = {
  applications: JobApplication[]
  onEdit: (application: JobApplication) => void
  onDelete: (application: JobApplication) => void
  actionsDisabled: boolean
  deletingId: number | null
}

const statusColors = {
  APPLIED: 'text-body',
  INTERVIEW: 'text-link',
  OFFER: 'text-positive',
  REJECTED: 'text-danger',
}

export default function ApplicationTable(props: ApplicationTableProps) {
  return (
    <section
      aria-busy={props.deletingId !== null}
      className="surface-panel mt-8 overflow-hidden rounded-2xl border border-edge bg-surface"
    >
      <h2 className="border-b border-edge px-5 py-4 text-lg font-semibold">
        Applications
      </h2>

      {props.applications.length === 0 ? (
        <p className="p-5 text-muted">
          No matching applications.
        </p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full min-w-[760px] text-left text-sm">
            <caption className="sr-only">
              Job applications
            </caption>

            <thead className="border-b border-edge text-muted">
              <tr>
                <th scope="col" className="px-5 py-3 font-medium">
                  Company
                </th>
                <th scope="col" className="px-5 py-3 font-medium">
                  Position
                </th>
                <th scope="col" className="px-5 py-3 font-medium">
                  Status
                </th>
                <th scope="col" className="px-5 py-3 font-medium">
                  Applied date
                </th>
                <th scope="col" className="px-5 py-3 font-medium">
                  Actions
                </th>
              </tr>
            </thead>

            <tbody className="divide-y divide-edge">
              {props.applications.map((application) => (
                <tr key={application.id} className="hover:bg-hover">
                  <th scope="row" className="px-5 py-4 font-medium">
                    {application.company}
                  </th>

                  <td className="px-5 py-4">
                    {application.position}
                  </td>

                  <td className="px-5 py-4">
                    <span className={statusColors[application.status]}>
                      {application.status}
                    </span>
                  </td>

                  <td className="px-5 py-4 text-muted">
                    {application.appliedDate}
                  </td>

                  <td className="px-5 py-4">
                    <div className="flex gap-2">
                      <button
                        type="button"
                        disabled={props.actionsDisabled}
                        onClick={() => props.onEdit(application)}
                        aria-label={'Edit application for ' + application.company}
                        className="rounded-lg border border-control px-3 py-2 text-sm text-strong hover:bg-hover focus:outline-none focus:ring-2 focus:ring-accent disabled:cursor-not-allowed disabled:opacity-50"
                      >
                        Edit
                      </button>
                      <button
                        type="button"
                        disabled={props.actionsDisabled}
                        onClick={() => props.onDelete(application)}
                        aria-label={'Delete application for ' + application.company}
                        className="rounded-lg border border-danger-edge px-3 py-2 text-sm text-danger hover:bg-danger-bg focus:outline-none focus:ring-2 focus:ring-danger disabled:cursor-not-allowed disabled:opacity-50"
                      >
                        {props.deletingId === application.id ? 'Deleting...' : 'Delete'}
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
