type StatCardProps = {
  label: string
  value: number
  valueClassName: string
}

export default function StatCard(props: StatCardProps) {
  return (
    <dl className="surface-panel rounded-2xl border border-edge bg-surface p-5">
      <dt className="text-sm text-muted">
        {props.label}
      </dt>

      <dd className={'mt-2 text-3xl font-semibold ' + props.valueClassName}>
        {props.value}
      </dd>
    </dl>
  )
}
