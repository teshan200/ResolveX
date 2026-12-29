import { useEffect, useState } from 'react'
import { getWorkingSchedule, saveWorkingSchedule } from '../../services/workingScheduleService'
import type { ScheduleDay } from '../../services/workingScheduleService'

const message = (error: unknown) => (error instanceof Error ? error.message : 'Something went wrong. Please try again.')

/**
 * The working schedule of the General settings tab: loaded once, edited here, stored by save(). Kept above the tabs, so
 * unsaved changes survive a look at Branding.
 */
export function useWorkingSchedule() {
  const [schedule, setSchedule] = useState<ScheduleDay[] | null>(null)
  const [loadProblem, setLoadProblem] = useState('')
  const [saveProblem, setSaveProblem] = useState('')
  const [saving, setSaving] = useState(false)
  const [saved, setSaved] = useState(false)
  // Raised to load again after a failure.
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let current = true
    getWorkingSchedule()
      .then((days) => {
        if (!current) return
        setSchedule(days)
        setLoadProblem('')
      })
      .catch((error: unknown) => current && setLoadProblem(message(error)))
    return () => {
      current = false
    }
  }, [attempt])

  const update = (day: string, patch: Partial<ScheduleDay>) => {
    setSaved(false)
    setSaveProblem('')
    setSchedule((rows) => rows && rows.map((r) => (r.day === day ? { ...r, ...patch } : r)))
  }

  async function save() {
    if (!schedule) return
    setSaving(true)
    setSaved(false)
    setSaveProblem('')
    try {
      setSchedule(await saveWorkingSchedule(schedule))
      setSaved(true)
    } catch (error) {
      setSaveProblem(message(error))
    } finally {
      setSaving(false)
    }
  }

  return { schedule, update, save, saving, saved, saveProblem, loadProblem, reload: () => setAttempt((n) => n + 1) }
}
