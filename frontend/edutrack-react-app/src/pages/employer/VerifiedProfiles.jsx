import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Users, UserCheck, ArrowRight } from 'lucide-react'
import DashboardLayout from '../../layouts/DashboardLayout'
import Card from '../../components/ui/Card'
import Table, { Tr, Td } from '../../components/ui/Table'
import Button from '../../components/ui/Button'
import EmptyState from '../../components/ui/EmptyState'
import { Input } from '../../components/ui/Input'
import { useAuth } from '../../context/AuthContext'

export default function VerifiedProfiles() {
  const navigate = useNavigate()
  const { token } = useAuth()
  const [students, setStudents] = useState([])
  const [searchQuery, setSearchQuery] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    if (!token) return
    let cancelled = false
    fetch('/api/activities/employer/profiles', {
      headers: { Authorization: `Bearer ${token}` },
      cache: 'no-store'
    })
      .then(async res => {
        if (!res.ok) throw new Error('Unable to load verified profiles.')
        return res.json()
      })
      .then(data => { if (!cancelled) setStudents(Array.isArray(data) ? data : []) })
      .catch(err => { if (!cancelled) setError(err.message) })
      .finally(() => { if (!cancelled) setLoading(false) })
    return () => { cancelled = true }
  }, [token])

  const rows = students.filter(student =>
    (student.fullName || '').toLowerCase().includes(searchQuery.trim().toLowerCase())
  )

  return (
    <DashboardLayout title="Verified Profiles" subtitle="Institution-verified student achievement profiles">
      <Card className="p-0 overflow-hidden border-slate-200/60 shadow-sm">
        <div className="p-6 border-b border-slate-100 dark:border-slate-800 bg-white dark:bg-slate-900 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-teal-50 text-teal-600 flex items-center justify-center">
              <Users size={20} strokeWidth={2.5} />
            </div>
            <div>
              <h3 className="text-lg font-bold text-slate-900 dark:text-white">Eligible Profiles</h3>
              <p className="text-sm text-slate-500 dark:text-slate-400">Students with verified institutional records.</p>
            </div>
          </div>
          <span className="text-sm font-semibold text-slate-500 dark:text-slate-400">{rows.length} profiles</span>
        </div>

        <div className="p-4 border-b border-slate-100 dark:border-slate-800 bg-slate-50 dark:bg-slate-900/50">
          <Input
            placeholder="Search by student name..."
            value={searchQuery}
            onChange={e => setSearchQuery(e.target.value)}
            className="w-full sm:w-64 bg-white dark:bg-slate-900"
          />
        </div>

        {error ? (
          <div className="p-6 text-sm text-rose-600">{error}</div>
        ) : loading ? (
          <div className="p-10 text-center text-slate-500">Loading verified profiles…</div>
        ) : rows.length === 0 ? (
          <div className="p-10">
            <EmptyState
              icon={UserCheck}
              title={searchQuery ? 'No profiles found' : 'No verified profiles found'}
              message={searchQuery ? `No verified profiles matching "${searchQuery}"` : 'There are currently no students with verified records available for viewing.'}
            />
          </div>
        ) : (
          <Table columns={['Student Profile', 'Verified Activities', 'Action']}>
            {rows.map((student, index) => (
              <Tr key={student.profileReference} striped={index % 2 === 1}>
                <Td bold>
                  <p className="font-bold text-slate-900 dark:text-white truncate max-w-[200px] lg:max-w-xs">{student.fullName || 'Student'}</p>
                </Td>
                <Td>{student.verifiedActivityCount} {student.verifiedActivityCount === 1 ? 'Record' : 'Records'}</Td>
                <Td>
                  <Button
                    variant="ghost"
                    size="sm"
                    onClick={() => navigate(`/employer/students/${encodeURIComponent(student.profileReference)}`)}
                    className="text-teal-600 hover:bg-teal-50 py-1 px-3 h-auto"
                  >
                    View Details <ArrowRight size={14} className="ml-1.5" />
                  </Button>
                </Td>
              </Tr>
            ))}
          </Table>
        )}
      </Card>
    </DashboardLayout>
  )
}
