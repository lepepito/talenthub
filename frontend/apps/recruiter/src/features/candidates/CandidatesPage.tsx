import SearchRounded from '@mui/icons-material/SearchRounded';
import TuneRounded from '@mui/icons-material/TuneRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import Drawer from '@mui/material/Drawer';
import FormControlLabel from '@mui/material/FormControlLabel';
import InputAdornment from '@mui/material/InputAdornment';
import LinearProgress from '@mui/material/LinearProgress';
import Pagination from '@mui/material/Pagination';
import Paper from '@mui/material/Paper';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import { useSearchCandidatesQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import { PageHeader } from '../../ui/PageHeader';
import { AddToPoolDialog, TagDialog } from '../talent/BulkDialogs';
import { NotFoundPage } from '../shell/NotFoundPage';
import { useAppSelector } from '../../app/store';
import { cleared, readCriteria, selectedCount, toggle, toParams, type Criteria } from './criteria';
import { Facets } from './Facets';
import { ResultRow } from './ResultRow';

const SIZE = 20;
const NONE: ReadonlySet<string> = new Set();

export function CandidatesPage() {
  const role = useAppSelector((s) => s.auth.user?.role);
  // La CVthèque couvre toutes les offres : elle est réservée aux recruteurs.
  return role === 'HIRING_MANAGER' ? <NotFoundPage /> : <CandidateSearch />;
}

function CandidateSearch() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const criteria = readCriteria(params);
  const [text, setText] = useState(criteria.q);
  const [drawer, setDrawer] = useState(false);
  const top = useRef<HTMLDivElement>(null);
  const update = (next: Criteria) => setParams(toParams(next), { replace: true });

  // La recherche suit la frappe, après une courte pause.
  const latest = useRef({ params, setParams });
  const written = useRef(criteria.q);
  useEffect(() => {
    latest.current = { params, setParams };
  });
  useEffect(() => {
    const timer = window.setTimeout(() => {
      const current = readCriteria(latest.current.params);
      if (current.q === text.trim()) return;
      written.current = text.trim();
      latest.current.setParams(toParams({ ...current, q: text, page: 0 }), { replace: true });
    }, 300);
    return () => window.clearTimeout(timer);
  }, [text]);
  // L'adresse peut aussi changer sans frappe (lien « Candidats » du menu) : le champ la suit.
  useEffect(() => {
    if (criteria.q !== written.current) {
      written.current = criteria.q;
      setText(criteria.q);
    }
  }, [criteria.q]);

  const query = toParams(criteria);
  query.set('size', String(SIZE));
  const { data, currentData, isFetching, error } = useSearchCandidatesQuery(query.toString(), {
    refetchOnMountOrArgChange: true,
  });
  const shown = currentData ?? data;
  const filtered = criteria.q !== '' || selectedCount(criteria) > 0;
  const reset = () => {
    written.current = '';
    setText('');
    update(cleared());
  };
  const goTo = (page: number) => {
    update({ ...criteria, page });
    top.current?.scrollIntoView({ block: 'start' });
  };

  // La sélection vaut pour une recherche : on la garde d'une page à l'autre, pas d'une requête à l'autre.
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const search = toParams({ ...criteria, page: 0 }).toString();
  const [selection, setSelection] = useState({ search, ids: NONE });
  const selected = selection.search === search ? selection.ids : NONE;
  const [dialog, setDialog] = useState<'tag' | 'pool' | null>(null);
  const select = (ids: string[], on: boolean) => {
    const next = new Set(selected);
    for (const id of ids) {
      if (on) next.add(id);
      else next.delete(id);
    }
    setSelection({ search, ids: next });
  };
  const pageIds = shown?.results.map((r) => r.candidateId) ?? [];
  const onPage = pageIds.filter((id) => selected.has(id)).length;
  const done = () => {
    setDialog(null);
    setSelection({ search, ids: NONE });
  };

  const facets = shown && (
    <Facets facets={shown.facets} criteria={criteria} onToggle={(f, v) => update(toggle(criteria, f, v))} />
  );

  return (
    <>
      <Box ref={top} />
      <PageHeader title={t('search.title')} description={t('search.intro')} />
      <TextField
        type="search"
        autoFocus
        value={text}
        onChange={(e) => setText(e.target.value)}
        placeholder={t('search.placeholder')}
        helperText={t('search.hint')}
        size="medium"
        slotProps={{
          htmlInput: { 'aria-label': t('search.label'), maxLength: 200 },
          input: {
            startAdornment: (
              <InputAdornment position="start">
                <SearchRounded />
              </InputAdornment>
            ),
          },
        }}
        sx={{ maxWidth: 720, mb: 3 }}
      />
      <Box sx={{ height: 4, mb: 1 }}>{isFetching && <LinearProgress aria-label={t('common.loading')} />}</Box>

      {error && !shown && <Alert severity="error">{errorMessage(error, t)}</Alert>}

      {shown && (
        <Box sx={{ display: 'grid', gridTemplateColumns: { xs: 'minmax(0, 1fr)', md: '240px minmax(0, 1fr)' }, gap: 4 }}>
          <Box component="aside" aria-label={t('search.filters')} sx={{ display: { xs: 'none', md: 'block' } }}>
            {facets}
          </Box>

          <Box sx={{ minWidth: 0 }}>
            <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 1.5, mb: 1.5, minHeight: 36 }}>
              <Typography role="status" sx={{ fontWeight: 650 }}>
                {t('search.total', { count: shown.total })}
              </Typography>
              <Button
                variant="outlined"
                startIcon={<TuneRounded />}
                onClick={() => setDrawer(true)}
                sx={{ display: { md: 'none' }, marginInlineStart: 'auto' }}
              >
                {selectedCount(criteria) > 0
                  ? t('search.filtersCount', { count: selectedCount(criteria) })
                  : t('search.filters')}
              </Button>
              {filtered && (
                <Button onClick={reset} sx={{ marginInlineStart: { md: 'auto' } }}>
                  {t('search.clear')}
                </Button>
              )}
            </Box>

            {!support && shown.results.length > 0 && (
              <Box sx={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 1.5, mb: 1, minHeight: 40 }}>
                <FormControlLabel
                  sx={{ marginInlineStart: { xs: 0, sm: 0.25 }, marginInlineEnd: 1 }}
                  control={
                    <Checkbox
                      size="small"
                      checked={onPage === pageIds.length}
                      indeterminate={onPage > 0 && onPage < pageIds.length}
                      onChange={(e) => select(pageIds, e.target.checked)}
                    />
                  }
                  label={<Typography variant="body2">{t('search.selectPage')}</Typography>}
                />
                {selected.size > 0 && (
                  <>
                    <Typography variant="body2" role="status" sx={{ fontWeight: 650 }}>
                      {t('search.selected', { count: selected.size })}
                    </Typography>
                    <Button size="small" variant="outlined" onClick={() => setDialog('tag')}>
                      {t('talent.tag')}
                    </Button>
                    <Button size="small" variant="outlined" onClick={() => setDialog('pool')}>
                      {t('talent.addToPool')}
                    </Button>
                    <Button size="small" color="secondary" onClick={() => setSelection({ search, ids: NONE })}>
                      {t('search.unselect')}
                    </Button>
                  </>
                )}
              </Box>
            )}

            {shown.results.length === 0 ? (
              <Paper variant="outlined" sx={{ p: 4, textAlign: 'center' }}>
                <Typography color="textSecondary">{t(filtered ? 'search.noMatch' : 'search.empty')}</Typography>
              </Paper>
            ) : (
              <Paper component="ul" variant="outlined" sx={{ listStyle: 'none', m: 0, p: 0, overflow: 'hidden' }}>
                {shown.results.map((candidate) => (
                  <ResultRow
                    key={candidate.candidateId}
                    candidate={candidate}
                    selected={selected.has(candidate.candidateId)}
                    onSelect={support ? undefined : (on) => select([candidate.candidateId], on)}
                  />
                ))}
              </Paper>
            )}

            {shown.total > SIZE && (
              <Pagination
                sx={{ mt: 2, display: 'flex', justifyContent: 'center' }}
                count={Math.min(500, Math.ceil(shown.total / SIZE))}
                page={criteria.page + 1}
                onChange={(_, page) => goTo(page - 1)}
              />
            )}
          </Box>
        </Box>
      )}

      {dialog === 'tag' && <TagDialog candidateIds={[...selected]} onClose={() => setDialog(null)} onDone={done} />}
      {dialog === 'pool' && <AddToPoolDialog candidateIds={[...selected]} onClose={() => setDialog(null)} onDone={done} />}

      <Drawer
        anchor="bottom"
        open={drawer}
        onClose={() => setDrawer(false)}
        slotProps={{ paper: { sx: { maxHeight: '80vh', p: 2.5 }, role: 'dialog', 'aria-label': t('search.filters') } }}
      >
        {facets}
        <Button variant="contained" onClick={() => setDrawer(false)} sx={{ mt: 2, position: 'sticky', bottom: 0 }}>
          {t('search.showResults', { count: shown?.total ?? 0 })}
        </Button>
      </Drawer>
    </>
  );
}
