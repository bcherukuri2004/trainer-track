import { useQuery } from '@tanstack/react-query';
import { adminApi } from '../api/endpoints';

export function TrainerSelect({ value, onChange, id = 'f-trainer' }: { value: string; onChange: (v: string) => void; id?: string }) {
  const q = useQuery({ queryKey: ['admin', 'trainer-options'], queryFn: adminApi.trainerOptions, staleTime: 60_000 });
  return (
    <div className="field">
      <label htmlFor={id}>Trainer</label>
      <select id={id} className="input" value={value} onChange={(e) => onChange(e.target.value)}>
        <option value="">All trainers</option>
        {q.data?.map((t) => <option key={t.id} value={t.id}>{t.fullName}{t.active ? '' : ' (deactivated)'}</option>)}
      </select>
    </div>
  );
}

export function BranchSelect({ value, onChange, id = 'f-branch' }: { value: string; onChange: (v: string) => void; id?: string }) {
  const q = useQuery({ queryKey: ['admin', 'branch-options'], queryFn: adminApi.branchOptions, staleTime: 60_000 });
  return (
    <div className="field">
      <label htmlFor={id}>Branch</label>
      <select id={id} className="input" value={value} onChange={(e) => onChange(e.target.value)}>
        <option value="">All branches</option>
        {q.data?.map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
      </select>
    </div>
  );
}

export function DateField({ label, value, onChange, id }: { label: string; value: string; onChange: (v: string) => void; id: string }) {
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <input id={id} type="date" className="input" value={value} onChange={(e) => onChange(e.target.value)} />
    </div>
  );
}
