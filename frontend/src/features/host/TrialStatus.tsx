import { useTranslation } from 'react-i18next'
import { formatDay } from '../calendar/dates'
import { formatKz } from '../calendar/money'

export interface Subscription {
  status: 'NOT_STARTED' | 'TRIAL' | 'TRIAL_ENDED'
  /** The last free day. */
  trialEndsOn: string | null
  daysLeft: number | null
  usage: { liveListings: number; confirmedBookings: number; confirmedTotal: number }
}

/** About three months. Only for the bar; the days left come from the API. */
const TRIAL_DAYS = 92

/** The free trial, and the numbers that plans will be limited by. */
export function TrialStatus({ subscription }: { subscription: Subscription }) {
  const { t, i18n } = useTranslation()
  const { status, trialEndsOn, daysLeft, usage } = subscription
  return (
    <section className="trial">
      <h2>{t('trial.title')}</h2>
      <p>
        <strong>{t(`trial.status.${status}`)}</strong>
        {status === 'TRIAL' && <> · {daysLeft === 0 ? t('trial.lastDay') : t('trial.daysLeft', { count: daysLeft ?? 0 })}</>}
      </p>
      {status === 'TRIAL' && (
        <div className="trial-bar" aria-hidden="true"><div style={{ width: `${Math.min(100, ((daysLeft ?? 0) / TRIAL_DAYS) * 100)}%` }} /></div>
      )}
      <p className="muted">{t(`trial.explain.${status}`, { end: trialEndsOn && formatDay(trialEndsOn, i18n.language) })}</p>
      <dl className="quote">
        <div><dt>{t('trial.liveListings')}</dt><dd>{usage.liveListings}</dd></div>
        <div><dt>{t('trial.confirmed')}</dt><dd>{usage.confirmedBookings}</dd></div>
        <div><dt>{t('trial.total')}</dt><dd>{formatKz(usage.confirmedTotal)}</dd></div>
      </dl>
    </section>
  )
}
