import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { ArrowLeft, Download, ShieldCheck } from 'lucide-react'
import DashboardLayout from '../../layouts/DashboardLayout'
import Card from '../../components/ui/Card'
import Button from '../../components/ui/Button'
import Table, { Tr, Td } from '../../components/ui/Table'
import { useAuth } from '../../context/AuthContext'

function formatDate(date) {
  if (!date) return '—'
  const parsed = new Date(date)
  return Number.isNaN(parsed.getTime()) ? date : parsed.toLocaleDateString()
}

export default function EmployerStudentProfile() {
  const { profileReference } = useParams()
  const navigate = useNavigate()
  const { token } = useAuth()
  const [profile, setProfile] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [downloadingId, setDownloadingId] = useState(null)

  useEffect(() => {
    if (!token || !profileReference) return
    let cancelled = false
    fetch(`/api/activities/employer/profiles/${encodeURIComponent(profileReference)}`, {
      headers: { Authorization: `Bearer ${token}` },
      cache: 'no-store'
    })
      .then(async res => {
        if (!res.ok) throw new Error(res.status === 404 ? 'Verified profile not found.' : 'Unable to load this verified profile.')
        return res.json()
      })
      .then(data => { if (!cancelled) setProfile(data) })
      .catch(err => { if (!cancelled) setError(err.message) })
      .finally(() => { if (!cancelled) setLoading(false) })
    return () => { cancelled = true }
  }, [token, profileReference])

  const downloadCertificate = async (activity) => {
    if (!activity.certificateReference || !token) return
    setDownloadingId(activity.id)
    setError('')
    try {
      const res = await fetch(`/api/files/${encodeURIComponent(activity.certificateReference)}`, {
        headers: { Authorization: `Bearer ${token}` }
      })
      if (!res.ok) throw new Error('Unable to retrieve this verified certificate.')
      const objectUrl = URL.createObjectURL(await res.blob())
      const link = document.createElement('a')
      link.href = objectUrl
      link.download = 'verified-certificate'
      document.body.appendChild(link)
      link.click()
      link.remove()
      URL.revokeObjectURL(objectUrl)
    } catch (err) {
      setError(err.message)
    } finally {
      setDownloadingId(null)
    }
  }

  return (
    <DashboardLayout title={profile?.fullName ? `${profile.fullName}'s Verified Profile` : 'Verified Profile'} subtitle="Only institution-verified achievements are shown">
      <Button variant="ghost" onClick={() => navigate('/employer/verified-profiles')} className="mb-4">
        <ArrowLeft size={16} className="mr-2" /> Back to Verified Profiles
      </Button>

      {loading ? (
        <div className="py-16 text-center text-slate-500">Loading verified profile…</div>
      ) : error && !profile ? (
        <div className="p-4 rounded-lg bg-rose-50 border border-rose-200 text-rose-700">{error}</div>
      ) : profile ? (
        <>
          <Card className="p-6 mb-6">
            <div className="flex items-center gap-3">
              <ShieldCheck size={24} className="text-teal-600" />
              <div>
                <h2 className="text-xl font-bold text-slate-900 dark:text-white">{profile.fullName || 'Student'}</h2>
                <p className="text-sm text-slate-500">{profile.verifiedAchievements.length} verified achievements</p>
              </div>
            </div>
          </Card>

          {error && <div className="mb-4 p-3 rounded-lg bg-rose-50 border border-rose-200 text-sm text-rose-700">{error}</div>}
          <Card className="p-0 overflow-hidden">
            <Table columns={['Achievement', 'Category', 'Date', 'Evidence']}>
              {profile.verifiedAchievements.map((activity, index) => (
                <Tr key={activity.id} striped={index % 2 === 1}>
                  <Td bold>{activity.title}</Td>
                  <Td>{activity.category}</Td>
                  <Td>{formatDate(activity.activityDate)}</Td>
                  <Td>
                    {activity.certificateReference ? (
                      <Button variant="ghost" size="sm" disabled={downloadingId === activity.id} onClick={() => downloadCertificate(activity)}>
                        <Download size={14} className="mr-1" /> {downloadingId === activity.id ? 'Loading…' : 'Download'}
                      </Button>
                    ) : '—'}
                  </Td>
                </Tr>
              ))}
            </Table>
          </Card>
        </>
      ) : null}
    </DashboardLayout>
  )
}
