import { useState, type ChangeEvent } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { adminApi } from '../api/endpoints';
import type { ImportResult } from '../api/types';
import { csvCell, saveText } from '../lib/files';
import { ErrorBox, Modal, Spinner, toast } from './ui';

const MAX_BYTES = 1_000_000;

const TEMPLATES = {
  trainers: {
    title: 'Import trainers',
    file: 'trainertrack-trainers-template.csv',
    csv: 'full_name,email,phone,password\nAsha Rao,asha.rao@example.com,+91 98765 43210,\nVikram Reddy,vikram@example.com,,TempPass123\n',
    help: 'Required: full_name, email. Leave password empty and a temporary one is generated for you.',
  },
  branches: {
    title: 'Import branches',
    file: 'trainertrack-branches-template.csv',
    csv: 'code,name,address,latitude,longitude,radius_meters\nHYD-LKP,Hyderabad - Lakdikapul,"Mustafa Tower, Red Hills Road",17.4036,78.4620,150\n',
    help: 'Required: code, name, latitude, longitude, radius_meters (10–5000). Each branch gets its own QR code.',
  },
} as const;

export function ImportDialog({ kind, onClose }: { kind: 'trainers' | 'branches'; onClose: () => void }) {
  const qc = useQueryClient();
  const t = TEMPLATES[kind];
  const [csv, setCsv] = useState<string | null>(null);
  const [fileName, setFileName] = useState('');
  const [fileError, setFileError] = useState<string | null>(null);
  const [preview, setPreview] = useState<ImportResult | null>(null);
  const [done, setDone] = useState<ImportResult | null>(null);

  const check = useMutation({
    mutationFn: (text: string) => adminApi.importCsv(kind, text, true),
    onSuccess: setPreview,
  });
  const commit = useMutation({
    mutationFn: () => adminApi.importCsv(kind, csv ?? '', false),
    onSuccess: (r) => {
      if (r.imported) {
        setDone(r);
        toast(`Imported ${r.total} ${kind}`);
        void qc.invalidateQueries({ queryKey: ['admin'] });
      } else {
        setPreview(r); // data changed since the preview (e.g. someone added the same email)
      }
    },
  });

  async function onFile(e: ChangeEvent<HTMLInputElement>) {
    const f = e.target.files?.[0];
    setPreview(null); setFileError(null); check.reset(); commit.reset();
    if (!f) return;
    if (f.size > MAX_BYTES) {
      setFileError('This file is larger than 1 MB. Split it into smaller files.');
      return;
    }
    const text = await f.text();
    setFileName(f.name);
    setCsv(text);
    check.mutate(text);
  }

  const passwords = done?.rows.filter((r) => r.generatedPassword) ?? [];

  return (
    <Modal title={t.title} onClose={onClose}>
      {done ? (
        <div className="stack">
          <div className="alert alert-ok" role="status">Imported {done.total} {kind}.</div>
          {passwords.length > 0 && (
            <>
              <p className="small">
                Temporary passwords were created for {passwords.length} trainer{passwords.length === 1 ? '' : 's'}.
                <strong> They won’t be shown again</strong>. Download them now and share each one privately.
              </p>
              <button className="btn" type="button" onClick={() => saveText('trainertrack-temporary-passwords.csv',
                ['email,temporary_password', ...passwords.map((r) => `${csvCell(r.values[1])},${csvCell(r.generatedPassword!)}`)].join('\r\n'))}>
                Download passwords
              </button>
            </>
          )}
          <button className="btn btn-secondary" type="button" onClick={onClose}>Close</button>
        </div>
      ) : (
        <div className="stack">
          <p className="small">{t.help}</p>
          <div className="row">
            <button className="btn btn-secondary btn-sm" type="button" onClick={() => saveText(t.file, t.csv)}>Download template</button>
          </div>
          <div className="field">
            <label htmlFor="import-file">CSV file</label>
            <input id="import-file" className="input" type="file" accept=".csv,text/csv" onChange={(e) => void onFile(e)} />
            <span className="hint">Up to 2,000 rows and 1 MB. Save from Excel as “CSV UTF-8”.</span>
          </div>
          {fileError && <div className="alert alert-bad" role="alert">{fileError}</div>}
          {check.isPending && <p className="small"><Spinner label="Checking" /> Checking {fileName}…</p>}
          <ErrorBox error={check.error ?? commit.error} />
          {preview && (
            <>
              <div className={`alert ${preview.invalid ? 'alert-bad' : 'alert-ok'}`} role="status">
                {preview.invalid
                  ? `${preview.invalid} of ${preview.total} rows need fixing. Nothing will be imported until every row is valid.`
                  : `All ${preview.total} rows look good.`}
              </div>
              <div className="table-wrap import-preview" tabIndex={0}>
                <table className="data">
                  <thead><tr><th>Line</th>{preview.columns.map((c) => <th key={c}>{c}</th>)}<th>Problems</th></tr></thead>
                  <tbody>
                    {preview.rows.map((r) => (
                      <tr key={r.line} className={r.errors.length ? 'row-bad' : ''}>
                        <td>{r.line}</td>
                        {r.values.map((v, i) => <td key={i}>{v}</td>)}
                        <td>{r.errors.length ? <ul className="err-list">{r.errors.map((e) => <li key={e}>{e}</li>)}</ul> : '✓'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <div className="row">
                <button className="btn" type="button" disabled={preview.invalid > 0 || commit.isPending} onClick={() => commit.mutate()}>
                  {commit.isPending ? <Spinner label="Importing" /> : `Import ${preview.total} ${kind}`}
                </button>
                <button className="btn btn-secondary" type="button" onClick={onClose}>Cancel</button>
              </div>
            </>
          )}
        </div>
      )}
    </Modal>
  );
}
