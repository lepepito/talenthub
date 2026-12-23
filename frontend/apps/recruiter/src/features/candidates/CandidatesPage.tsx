import SearchRounded from '@mui/icons-material/SearchRounded';
import TuneRounded from '@mui/icons-material/TuneRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Drawer from '@mui/material/Drawer';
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
import { NotFoundPage } from '../shell/NotFoundPage';
import { useAppSelector } from '../../app/store';
import { cleared, readCriteria, selectedCount, toggle, toParams, type Criteria } from './criteria';
import { Facets } from './Facets';
import { ResultRow } from './ResultRow';

const SIZE = 20;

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

            {shown.results.length === 0 ? (
              <Paper variant="outlined" sx={{ p: 4, textAlign: 'center' }}>
                <Typography color="text.secondary">{t(filtered ? 'search.noMatch' : 'search.empty')}</Typography>
              </Paper>
            ) : (
              <Paper component="ul" variant="outlined" sx={{ listStyle: 'none', m: 0, p: 0, overflow: 'hidden' }}>
                {shown.results.map((candidate) => (
                  <ResultRow key={candidate.candidateId} candidate={candidate} />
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
