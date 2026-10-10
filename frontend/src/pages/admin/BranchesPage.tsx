import { useState, type FormEvent } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { adminApi, type BranchInput } from '../../api/endpoints';
import type { Branch } from '../../api/types';
import { QrImage } from '../../components/QrImage';
import { ImportDialog } from '../../components/ImportDialog';
import { ErrorBox, Field, Modal, PageLoading, Pagination, Spinner, toast } from '../../components/ui';
import { formatDate, formatMeters } from '../../lib/format';
import { getPosition } from '../../lib/geo';

function num(s: string): number | null {
  if (s.trim() === '') return null;
  const n = Number(s);
  return Number.isFinite(n) ? n : null;
}

function BranchForm({ branch, onDone }: { branch: Branch | null; onDone: () => void }) {
  const qc = useQueryClient();
  const [v, setV] = useState({
    code: branch?.code ?? '', name: branch?.name ?? '', address: branch?.address ?? '',
    latitude: branch ? String(branch.latitude) : '', longitude: branch ? String(branch.longitude) : '',
    radiusMeters: branch ? String(branch.radiusMeters) : '150',
  });
  const [locError, setLocError] = useState<string | null>(null);
  const [locating, setLocating] = useState(false);
  const save = useMutation({
    mutationFn: () => {
      const body: BranchInput = {
        code: v.code.trim(), name: v.name, address: v.address,
        latitude: num(v.latitude), longitude: num(v.longitude), radiusMeters: num(v.radiusMeters),
      };
      return branch ? adminApi.updateBranch(branch.id, body) : adminApi.createBranch(body);
    },
    onSuccess: () => {
      toast(branch ? 'Branch updated' : 'Branch added');
      void qc.invalidateQueries({ queryKey: ['admin'] });
      onDone();
    },
  });
  const fe = save.error instanceof ApiError ? save.error.fieldErrors : {};

  async function fillFromDevice() {
    setLocating(true); setLocError(null);
    try {
      const c = await getPosition();
      setV((x) => ({ ...x, latitude: c.latitude.toFixed(6), longitude: c.longitude.toFixed(6) }));
      if (c.accuracy > 50) setLocError(`Your device reports ±${Math.round(c.accuracy)} m accuracy. Double-check the pin.`);
    } catch (e) {
      setLocError(e instanceof Error ? e.message : 'Location unavailable');
    } finally {
      setLocating(false);
    }
  }

  return (
    <form className="stack" onSubmit={(e: FormEvent) => { e.preventDefault(); save.mutate(); }} noValidate>
      <div className="form-grid">
        <Field label="Branch code" value={v.code} maxLength={30} required error={fe.code}
          onChange={(e) => setV({ ...v, code: e.target.value.toUpperCase() })} hint="Short ID, e.g. HYD-LKP" />
        <Field label="Name" value={v.name} maxLength={120} required error={fe.name}
          onChange={(e) => setV({ ...v, name: e.target.value })} />
      </div>
      <Field label="Address" value={v.address} maxLength={255} error={fe.address}
        onChange={(e) => setV({ ...v, address: e.target.value })} />
      <div className="form-grid">
        <Field label="Latitude" inputMode="decimal" value={v.latitude} required error={fe.latitude}
          onChange={(e) => setV({ ...v, latitude: e.target.value })} placeholder="17.403600" />
        <Field label="Longitude" inputMode="decimal" value={v.longitude} required error={fe.longitude}
          onChange={(e) => setV({ ...v, longitude: e.target.value })} placeholder="78.462000" />
        <Field label="Allowed radius (m)" inputMode="numeric" value={v.radiusMeters} required error={fe.radiusMeters}
          onChange={(e) => setV({ ...v, radiusMeters: e.target.value })} hint="10–5000 m. 100–200 m suits most buildings." />
      </div>
      <div className="row">
        <button className="btn btn-secondary btn-sm" type="button" onClick={() => void fillFromDevice()} disabled={locating}>
          {locating ? <Spinner label="Locating" /> : 'Use my current location'}
        </button>
        <span className="xs muted">Or copy coordinates from Google Maps (right-click the building).</span>
      </div>
      {locError && <p className="small text-bad">{locError}</p>}
      <ErrorBox error={save.error && Object.keys(fe).length === 0 ? save.error : null} />
      <div className="row">
        <button className="btn" type="submit" disabled={save.isPending}>
          {save.isPending ? <Spinner label="Saving" /> : branch ? 'Save changes' : 'Add branch'}
        </button>
        <button className="btn btn-secondary" type="button" onClick={onDone}>Cancel</button>
      </div>
    </form>
  );
}

function QrSheet({ branch: initial }: { branch: Branch }) {
  const qc = useQueryClient();
  const [branch, setBranch] = useState(initial);
  const [confirm, setConfirm] = useState(false);
  const regen = useMutation({
    mutationFn: () => adminApi.regenerateQr(branch.id),
    onSuccess: (b) => {
      setBranch(b); setConfirm(false);
      toast('New QR code issued');
      void qc.invalidateQueries({ queryKey: ['admin'] });
    },
  });
  return (
    <div className="stack">
      <div className="qr-sheet print-area">
        <QrImage payload={branch.qrPayload} size={260} label={`QR code for ${branch.name}`} />
        <div className="qr-sheet-text">
          <strong>{branch.name}</strong>
          <span className="small">Scan with TrainerTrack to start a session here.</span>
          <span className="xs muted">Issued {formatDate(branch.qrGeneratedAt)}</span>
        </div>
      </div>
      <details className="small">
        <summary>Typed code for trainers whose camera doesn’t work</summary>
        <p className="xs muted">Not printed, so a photo of the poster can’t be reused elsewhere. Share it only when needed.</p>
        <code className="qr-code-text">{branch.qrPayload}</code>
      </details>
      <div className="row">
        <button className="btn" type="button" onClick={() => window.print()}>Print</button>
        {!confirm
          ? <button className="btn btn-secondary" type="button" onClick={() => setConfirm(true)}>Issue new code</button>
          : (
            <div className="alert alert-warn stack-sm" style={{ width: '100%' }}>
              <span>The current printed QR will stop working immediately. Replace it at the branch.</span>
              <div className="row">
                <button className="btn btn-danger btn-sm" type="button" disabled={regen.isPending} onClick={() => regen.mutate()}>Issue new code</button>
                <button className="btn btn-secondary btn-sm" type="button" onClick={() => setConfirm(false)}>Cancel</button>
              </div>
            </div>
          )}
      </div>
      <ErrorBox error={regen.error} />
    </div>
  );
}

type Dialog = { kind: 'new' } | { kind: 'edit' | 'qr'; branch: Branch } | null;

export function BranchesPage() {
  const qc = useQueryClient();
  const [q, setQ] = useState('');
  const [page, setPage] = useState(0);
  const [dialog, setDialog] = useState<Dialog>(null);
  const [importing, setImporting] = useState(false);
  const list = useQuery({
    queryKey: ['admin', 'branches', q, page],
    queryFn: () => adminApi.branches({ q, page, size: 20 }),
    placeholderData: keepPreviousData,
  });
  const toggle = useMutation({
    mutationFn: (b: Branch) => adminApi.setBranchActive(b.id, !b.active),
    onSuccess: (b) => {
      toast(b.active ? 'Branch reopened' : 'Branch closed for new sessions');
      void qc.invalidateQueries({ queryKey: ['admin'] });
    },
  });
  const close = () => setDialog(null);
  return (
    <div className="stack">
      <div className="spread">
        <h1>Branches</h1>
        <div className="row">
          <button className="btn btn-secondary" type="button" onClick={() => setImporting(true)}>Import CSV</button>
          <button className="btn" type="button" onClick={() => setDialog({ kind: 'new' })}>Add branch</button>
        </div>
      </div>
      <div className="filters">
        <div className="field grow">
          <label htmlFor="b-q">Search</label>
          <input id="b-q" className="input" type="search" placeholder="Name, code or address" value={q}
            onChange={(e) => { setQ(e.target.value); setPage(0); }} />
        </div>
      </div>
      <ErrorBox error={toggle.error} />
      <section className="panel-flush">
        {list.isPending ? <PageLoading /> : list.isError ? <div style={{ padding: 16 }}><ErrorBox error={list.error} /></div>
          : list.data.content.length === 0 ? (
            <div className="empty">{q ? 'No branches match your search.' : 'No branches yet. Add one, then print its QR code for the room.'}</div>
          ) : (
            <>
              <div className="table-wrap" tabIndex={0}>
                <table className="data">
                  <thead><tr><th>Branch</th><th>Code</th><th>Location</th><th className="num">Radius</th><th>Status</th><th><span className="sr-only">Actions</span></th></tr></thead>
                  <tbody>
                    {list.data.content.map((b) => (
                      <tr key={b.id}>
                        <td>{b.name}{b.address && <div className="xs muted">{b.address}</div>}</td>
                        <td className="nowrap">{b.code}</td>
                        <td className="nowrap">
                          <a href={`https://www.google.com/maps?q=${b.latitude},${b.longitude}`} target="_blank" rel="noreferrer noopener">
                            {b.latitude.toFixed(5)}, {b.longitude.toFixed(5)}
                          </a>
                        </td>
                        <td className="num">{formatMeters(b.radiusMeters)}</td>
                        <td>{b.active ? <span className="pill pill-ok">Open</span> : <span className="pill pill-neutral">Closed</span>}</td>
                        <td className="actions">
                          <button className="btn btn-ghost btn-sm" type="button" onClick={() => setDialog({ kind: 'qr', branch: b })}>QR code</button>
                          <button className="btn btn-ghost btn-sm" type="button" onClick={() => setDialog({ kind: 'edit', branch: b })}>Edit</button>
                          <button className="btn btn-ghost btn-sm" type="button" disabled={toggle.isPending} onClick={() => toggle.mutate(b)}>
                            {b.active ? 'Close' : 'Reopen'}
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <Pagination page={list.data.page} totalPages={list.data.totalPages} onPage={setPage} />
            </>
          )}
      </section>
      {dialog?.kind === 'new' && <Modal title="Add branch" onClose={close}><BranchForm branch={null} onDone={close} /></Modal>}
      {dialog?.kind === 'edit' && <Modal title="Edit branch" onClose={close}><BranchForm branch={dialog.branch} onDone={close} /></Modal>}
      {dialog?.kind === 'qr' && <Modal title="Branch QR code" onClose={close}><QrSheet branch={dialog.branch} /></Modal>}
      {importing && <ImportDialog kind="branches" onClose={() => setImporting(false)} />}
    </div>
  );
}
