interface Props {
  label: string
  /** Left out where the name is already the heading. */
  name?: string
  phone: string | null
  email: string | null
}

/** Someone an admin may have to call or write to. */
export function Contact({ label, name, phone, email }: Props) {
  return (
    <p>
      <span className="muted">{label}:</span> {name}
      {phone && <>{name && ' · '}<a href={`tel:${phone}`}>{phone}</a></>}
      {email && <>{(name || phone) && ' · '}<a href={`mailto:${email}`}>{email}</a></>}
    </p>
  )
}
