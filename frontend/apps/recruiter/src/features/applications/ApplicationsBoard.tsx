import KeyboardOutlined from '@mui/icons-material/KeyboardOutlined';
import PersonAddAltRounded from '@mui/icons-material/PersonAddAltRounded';
import SearchRounded from '@mui/icons-material/SearchRounded';
import ViewKanbanOutlined from '@mui/icons-material/ViewKanbanOutlined';
import ViewListRounded from '@mui/icons-material/ViewListRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import Drawer from '@mui/material/Drawer';
import FormControlLabel from '@mui/material/FormControlLabel';
import IconButton from '@mui/material/IconButton';
import InputAdornment from '@mui/material/InputAdornment';
import LinearProgress from '@mui/material/LinearProgress';
import Menu from '@mui/material/Menu';
import MenuItem from '@mui/material/MenuItem';
import Paper from '@mui/material/Paper';
import { useTheme } from '@mui/material/styles';
import TextField from '@mui/material/TextField';
import ToggleButton from '@mui/material/ToggleButton';
import ToggleButtonGroup from '@mui/material/ToggleButtonGroup';
import Tooltip from '@mui/material/Tooltip';
import Typography from '@mui/material/Typography';
import { useDeferredValue, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import { useBoardQuery, useCompanySiteQuery, useMoveApplicationsMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { ApplicationSource, Offer, RejectionReason } from '../../api/types';
import { useToast } from '../../ui/Toast';
import { AddToPoolDialog, TagDialog } from '../talent/BulkDialogs';
import { AddCandidateDialog } from './AddCandidateDialog';
import { BulkMessageDialog } from './BulkMessageDialog';
import { CandidatePanel } from './CandidatePanel';
import { DEFAULT_FILTERS, filterCards, isFiltered, isMovable, needsAttention, type Filters, type Sort, type StatusFilter } from './filter';
import { KanbanView } from './KanbanView';
import { ListView } from './ListView';
import { MessageDialog } from './MessageDialog';
import { RejectDialog } from './RejectDialog';
import { ShortcutsDialog } from './ShortcutsDialog';
import { useShortcuts } from './useShortcuts';

type View = 'kanban' | 'list';
type OpenDialog =
  | { type: 'reject'; ids: string[]; reason?: RejectionReason }
  | { type: 'message'; id: string; reply?: boolean }
  | { type: 'bulkMessage'; recipients: { id: string; email: string | null }[] }
  | { type: 'tag' | 'pool'; candidateIds: string[] }
  | { type: 'add' }
  | { type: 'help' }
  | null;

const STATUSES: StatusFilter[] = ['open', 'ACTIVE', 'HIRED', 'REJECTED', 'WITHDRAWN', 'all'];
const SOURCES: ApplicationSource[] = ['CAREER_SITE', 'MANUAL', 'REFERRAL', 'JOB_BOARD', 'SOCIAL_NETWORK', 'AGENCY'];
const SORTS: Sort[] = ['recent', 'score', 'oldest', 'name', 'stale'];
const VIEW_KEY = 'talenthub.view';

function storedView(): View {
  try {
    return window.localStorage.getItem(VIEW_KEY) === 'list' ? 'list' : 'kanban';
  } catch {
    return 'kanban';
  }
}

const focusedCard = () =>
  (document.activeElement as HTMLElement | null)?.closest<HTMLElement>('[data-card-id]')?.dataset.cardId;

const focusCard = (id: string) => document.querySelector<HTMLElement>(`[data-card-id="${id}"] [data-open]`)?.focus();

/** Toutes les candidatures d'une offre : tableau ou liste, filtres, actions groupées, clavier. */
export function ApplicationsBoard({ offer, canWrite }: { offer: Offer; canWrite: boolean }) {
  const { t } = useTranslation();
  const toast = useToast();
  const theme = useTheme();
  const [params, setParams] = useSearchParams();
  const openId = params.get('candidature');
  // Les nouvelles candidatures apparaissent sans recharger la page.
  const { data: board, isLoading, error } = useBoardQuery(offer.id, { pollingInterval: 30_000 });
  const [move] = useMoveApplicationsMutation();
  const [filters, setFilters] = useState<Filters>(DEFAULT_FILTERS);
  const [view, setView] = useState<View>(storedView);
  const [selected, setSelected] = useState<ReadonlySet<string>>(new Set());
  const [dialog, setDialog] = useState<OpenDialog>(null);
  const [stageMenu, setStageMenu] = useState<HTMLElement | null>(null);
  const searchRef = useRef<HTMLInputElement>(null);
  const deferred = useDeferredValue(filters);

  const all = board?.applications ?? [];
  const stages = board?.stages ?? [];
  const cards = filterCards(all, deferred);
  // Une action groupée ne porte que sur les candidatures affichées.
  const chosen = cards.filter((card) => selected.has(card.id));
  const selection = chosen.map((card) => card.id);
  const chosenPeople = [...new Set(chosen.map((card) => card.candidateId))];

  const set = <K extends keyof Filters>(key: K, value: Filters[K]) => setFilters((f) => ({ ...f, [key]: value }));

  const openPanel = (id: string | null) =>
    setParams(
      (current) => {
        if (id) current.set('candidature', id);
        else current.delete('candidature');
        if (!id) current.delete('onglet');
        return current;
      },
      { replace: true },
    );

  const changeView = (next: View) => {
    setView(next);
    try {
      window.localStorage.setItem(VIEW_KEY, next);
    } catch {
      // Sans stockage, le choix vaut pour cette visite.
    }
  };

  const toggle = (id: string) =>
    setSelected((current) => {
      const next = new Set(current);
      if (!next.delete(id)) next.add(id);
      return next;
    });
  const toggleAll = () =>
    setSelected(selection.length === cards.length ? new Set() : new Set(cards.map((card) => card.id)));

  const moveTo = async (ids: string[], stageId: string) => {
    const movable = all.filter((c) => ids.includes(c.id) && isMovable(c) && c.stageId !== stageId).map((c) => c.id);
    if (movable.length === 0) return;
    setSelected(new Set());
    const result = await move({ offerId: offer.id, ids: movable, stageId });
    if (result.error) {
      toast(errorMessage(result.error, t));
      return;
    }
    const stage = stages.find((s) => s.id === stageId)?.name ?? '';
    const { updated, skipped } = result.data;
    toast(
      [t('applications.moved', { count: updated, stage }), skipped ? t('applications.skipped', { count: skipped }) : '']
        .filter(Boolean)
        .join('. '),
    );
  };

  // Seules les candidatures encore en cours peuvent être refusées.
  const askReject = (ids: string[], reason?: RejectionReason) => {
    const active = all.filter((c) => ids.includes(c.id) && c.status === 'ACTIVE').map((c) => c.id);
    if (active.length) setDialog({ type: 'reject', ids: active, reason });
  };

  // Ordre de parcours au clavier : colonne après colonne dans le tableau.
  const order = view === 'kanban' ? stages.flatMap((s) => cards.filter((c) => c.stageId === s.id)) : cards;

  const step = (delta: number) => {
    const current = openId ?? focusedCard();
    const index = order.findIndex((c) => c.id === current);
    const next = order[index < 0 ? 0 : Math.min(order.length - 1, Math.max(0, index + delta))];
    if (!next) return false;
    if (openId) openPanel(next.id);
    else focusCard(next.id);
    return true;
  };

  const jumpColumn = (delta: number) => {
    const card = order.find((c) => c.id === focusedCard());
    if (view !== 'kanban' || !card) return false;
    const columns = stages.map((s) => cards.filter((c) => c.stageId === s.id));
    let column = stages.findIndex((s) => s.id === card.stageId);
    const row = columns[column]?.findIndex((c) => c.id === card.id) ?? 0;
    // On saute les colonnes vides.
    do column += delta;
    while (columns[column]?.length === 0);
    const neighbours = columns[column] ?? [];
    const target = neighbours[Math.min(row, neighbours.length - 1)];
    if (target) focusCard(target.id);
    return true;
  };

  useShortcuts(
    (key) => {
      const focused = focusedCard();
      const target = openId ?? focused;
      const ids = openId ? [openId] : selection.length ? selection : focused ? [focused] : [];
      const forward = theme.direction === 'rtl' ? 'ArrowLeft' : 'ArrowRight';
      const backward = theme.direction === 'rtl' ? 'ArrowRight' : 'ArrowLeft';

      if (/^[1-9]$/.test(key)) {
        const stage = stages[Number(key) - 1];
        if (!canWrite || !stage || ids.length === 0) return false;
        void moveTo(ids, stage.id);
        return true;
      }
      switch (key) {
        case '?':
          setDialog({ type: 'help' });
          return true;
        case '/':
          searchRef.current?.focus();
          return true;
        case 'v':
          changeView(view === 'kanban' ? 'list' : 'kanban');
          return true;
        case 'j':
          return step(1);
        case 'k':
          return step(-1);
        // Les flèches gardent le défilement habituel tant qu'aucune carte n'a le focus.
        case 'ArrowDown':
          return focused ? step(1) : false;
        case 'ArrowUp':
          return focused ? step(-1) : false;
        case forward:
          return jumpColumn(1);
        case backward:
          return jumpColumn(-1);
        case 'o':
          if (!focused) return false;
          openPanel(focused);
          return true;
        case 'x':
          if (!focused) return false;
          toggle(focused);
          return true;
        case 'a':
          toggleAll();
          return true;
        case 'r':
          if (!canWrite || ids.length === 0) return false;
          askReject(ids);
          return true;
        case 'e':
          if (!canWrite || !target) return false;
          setDialog({ type: 'message', id: target });
          return true;
        case 'Escape':
          if (selected.size === 0) return false;
          setSelected(new Set());
          return true;
        default:
          return false;
      }
    },
    dialog === null,
  );

  if (isLoading) return <LinearProgress aria-label={t('common.loading')} />;
  if (!board) return <Alert severity="error">{errorMessage(error, t)}</Alert>;

  const viewProps = { stages, cards, selected, openId, onToggle: toggle, onOpen: openPanel };

  return (
    <Box>
      {all.length === 0 ? (
        <EmptyBoard
          offer={offer}
          canWrite={canWrite}
          anonymized={board.anonymized}
          onAdd={() => setDialog({ type: 'add' })}
        />
      ) : (
        <>
          <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1.5, alignItems: 'center', mb: 2 }}>
            <TextField
              inputRef={searchRef}
              value={filters.q}
              onChange={(e) => set('q', e.target.value)}
              onKeyDown={(e) => e.key === 'Escape' && (set('q', ''), searchRef.current?.blur())}
              placeholder={t('applications.search')}
              slotProps={{
                htmlInput: { 'aria-label': t('applications.search'), 'aria-keyshortcuts': '/' },
                input: {
                  startAdornment: (
                    <InputAdornment position="start">
                      <SearchRounded fontSize="small" />
                    </InputAdornment>
                  ),
                },
              }}
              sx={{ width: { xs: '100%', sm: 240 } }}
            />
            <TextField
              select
              label={t('applications.statusFilter')}
              value={filters.status}
              onChange={(e) => set('status', e.target.value as StatusFilter)}
              sx={{ width: { xs: '100%', sm: 240 } }}
            >
              {STATUSES.map((status) => (
                <MenuItem key={status} value={status}>
                  {t(`applications.statusFilters.${status}`)}
                </MenuItem>
              ))}
            </TextField>
            <TextField
              select
              label={t('applications.sourceFilter')}
              value={filters.source}
              onChange={(e) => set('source', e.target.value as ApplicationSource | '')}
              slotProps={{ select: { displayEmpty: true }, inputLabel: { shrink: true } }}
              sx={{ flex: { xs: '1 1 140px', sm: '0 0 170px' } }}
            >
              <MenuItem value="">{t('applications.allSources')}</MenuItem>
              {SOURCES.map((source) => (
                <MenuItem key={source} value={source}>
                  {t(`applications.sources.${source}`)}
                </MenuItem>
              ))}
            </TextField>
            <TextField
              select
              label={t('applications.sort.label')}
              value={filters.sort}
              onChange={(e) => set('sort', e.target.value as Sort)}
              sx={{ flex: { xs: '1 1 140px', sm: '0 0 225px' } }}
            >
              {SORTS.map((sort) => (
                <MenuItem key={sort} value={sort}>
                  {t(`applications.sort.${sort}`)}
                </MenuItem>
              ))}
            </TextField>
            {(filters.toReview || all.some((c) => needsAttention(c) && c.status === 'ACTIVE')) && (
              <FormControlLabel
                control={<Checkbox checked={filters.toReview} onChange={(e) => set('toReview', e.target.checked)} />}
                label={t('applications.toReview')}
              />
            )}
          </Box>

          <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, alignItems: 'center', mb: 2 }}>
            <Typography color="textSecondary" role="status">
              {cards.length === all.length
                ? t('applications.total', { count: all.length })
                : t('applications.shownOf', { shown: cards.length, count: all.length })}
            </Typography>
            <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, alignItems: 'center', marginInlineStart: 'auto' }}>
              <ToggleButtonGroup
                exclusive
                size="small"
                value={view}
                onChange={(_, next: View | null) => next && changeView(next)}
                aria-label={t('applications.view.label')}
              >
                <ToggleButton value="kanban" aria-label={t('applications.view.kanban')}>
                  <ViewKanbanOutlined fontSize="small" />
                </ToggleButton>
                <ToggleButton value="list" aria-label={t('applications.view.list')}>
                  <ViewListRounded fontSize="small" />
                </ToggleButton>
              </ToggleButtonGroup>
              <Tooltip title={t('applications.shortcuts.button')}>
                <IconButton
                  aria-label={t('applications.shortcuts.button')}
                  onClick={() => setDialog({ type: 'help' })}
                  sx={{ display: { xs: 'none', md: 'inline-flex' } }}
                >
                  <KeyboardOutlined />
                </IconButton>
              </Tooltip>
              {canWrite && (
                <Button variant="outlined" startIcon={<PersonAddAltRounded />} onClick={() => setDialog({ type: 'add' })}>
                  {t('applications.add')}
                </Button>
              )}
            </Box>
          </Box>

          {cards.length === 0 && isFiltered(deferred) && (
            <Alert
              severity="info"
              icon={false}
              sx={{ mb: 2 }}
              action={<Button onClick={() => setFilters(DEFAULT_FILTERS)}>{t('applications.clearFilters')}</Button>}
            >
              {t('applications.noMatch')}
            </Alert>
          )}
          {view === 'kanban' ? (
            <KanbanView {...viewProps} movable={canWrite} onMove={(ids, stageId) => void moveTo(ids, stageId)} />
          ) : (
            <ListView {...viewProps} onToggleAll={toggleAll} />
          )}
          {board.anonymized > 0 && (
            <Typography variant="body2" color="textSecondary" sx={{ mt: 2 }}>
              {t('applications.anonymizedNote', { count: board.anonymized })}
            </Typography>
          )}

          {selection.length > 0 && (
            <Paper
              variant="outlined"
              sx={{ position: 'sticky', bottom: 12, zIndex: 3, mt: 2, px: 2, py: 1, display: 'flex', flexWrap: 'wrap', gap: 1.5, alignItems: 'center', boxShadow: '0 8px 24px rgb(23 28 51 / 0.14)' }}
            >
              <Typography sx={{ fontWeight: 650 }} role="status">
                {t('applications.selected', { count: selection.length })}
              </Typography>
              {canWrite && (
                <>
                  <Button variant="contained" onClick={(e) => setStageMenu(e.currentTarget)} aria-haspopup="menu">
                    {t('applications.moveTo')}
                  </Button>
                  <Menu anchorEl={stageMenu} open={Boolean(stageMenu)} onClose={() => setStageMenu(null)}>
                    {stages.map((stage) => (
                      <MenuItem
                        key={stage.id}
                        onClick={() => {
                          setStageMenu(null);
                          void moveTo(selection, stage.id);
                        }}
                      >
                        <bdi>{stage.name}</bdi>
                      </MenuItem>
                    ))}
                  </Menu>
                  <Button onClick={() => setDialog({ type: 'bulkMessage', recipients: chosen.map((c) => ({ id: c.id, email: c.email })) })}>
                    {t('applications.bulk.write')}
                  </Button>
                  <Button onClick={() => setDialog({ type: 'tag', candidateIds: chosenPeople })}>{t('talent.tag')}</Button>
                  <Button onClick={() => setDialog({ type: 'pool', candidateIds: chosenPeople })}>{t('talent.addToPool')}</Button>
                  <Button color="error" onClick={() => askReject(selection)}>
                    {t('applications.reject')}
                  </Button>
                </>
              )}
              <Button color="secondary" onClick={() => setSelected(new Set())} sx={{ marginInlineStart: 'auto' }}>
                {t('applications.clearSelection')}
              </Button>
            </Paper>
          )}
        </>
      )}

      <Drawer
        anchor="right"
        open={openId !== null}
        onClose={() => openPanel(null)}
        slotProps={{
          paper: { role: 'dialog', 'aria-modal': true, 'aria-label': t('applications.panel.label'), sx: { width: { xs: '100%', sm: 560 } } },
        }}
      >
        {openId && (
          <CandidatePanel
            applicationId={openId}
            canWrite={canWrite}
            onClose={() => openPanel(null)}
            onMove={(stageId) => void moveTo([openId], stageId)}
            onReject={(reason) => askReject([openId], reason)}
            onMessage={(reply) => setDialog({ type: 'message', id: openId, reply })}
            onOpen={openPanel}
          />
        )}
      </Drawer>

      {dialog?.type === 'reject' && (
        <RejectDialog
          offerId={offer.id}
          ids={dialog.ids}
          initialReason={dialog.reason}
          onClose={() => setDialog(null)}
          onDone={() => {
            setDialog(null);
            setSelected(new Set());
          }}
        />
      )}
      {dialog?.type === 'bulkMessage' && (
        <BulkMessageDialog
          recipients={dialog.recipients}
          onClose={() => setDialog(null)}
          onDone={() => {
            setDialog(null);
            setSelected(new Set());
          }}
        />
      )}
      {dialog?.type === 'tag' && (
        <TagDialog
          candidateIds={dialog.candidateIds}
          onClose={() => setDialog(null)}
          onDone={() => {
            setDialog(null);
            setSelected(new Set());
          }}
        />
      )}
      {dialog?.type === 'pool' && (
        <AddToPoolDialog
          candidateIds={dialog.candidateIds}
          onClose={() => setDialog(null)}
          onDone={() => {
            setDialog(null);
            setSelected(new Set());
          }}
        />
      )}
      {dialog?.type === 'message' && (
        <MessageDialog applicationId={dialog.id} reply={dialog.reply} onClose={() => setDialog(null)} />
      )}
      {dialog?.type === 'add' && (
        <AddCandidateDialog
          offerId={offer.id}
          onClose={() => setDialog(null)}
          onAdded={(id) => {
            setDialog(null);
            openPanel(id);
          }}
        />
      )}
      {dialog?.type === 'help' && <ShortcutsDialog onClose={() => setDialog(null)} />}
    </Box>
  );
}

function EmptyBoard({
  offer,
  canWrite,
  anonymized,
  onAdd,
}: {
  offer: Offer;
  canWrite: boolean;
  anonymized: number;
  onAdd: () => void;
}) {
  const { t } = useTranslation();
  const toast = useToast();
  const { data: site } = useCompanySiteQuery();
  const published = offer.status === 'PUBLISHED';
  const url = site && `${site.url}/offres/${offer.slug}`;

  const copy = async () => {
    if (!url) return;
    await navigator.clipboard.writeText(url);
    toast(t('applications.copied'));
  };

  return (
    <Box sx={{ borderTop: 1, borderColor: 'divider', py: 6, textAlign: 'center', display: 'grid', gap: 2, justifyItems: 'center' }}>
      <Typography color="textSecondary">
        {anonymized > 0
          ? t('applications.anonymizedNote', { count: anonymized })
          : t(published ? 'applications.emptyPublished' : 'applications.emptyOther')}
      </Typography>
      {published && url && (
        <Typography sx={{ overflowWrap: 'anywhere' }}>
          <bdi dir="ltr">{url}</bdi>
        </Typography>
      )}
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, justifyContent: 'center' }}>
        {published && url && (
          <Button variant="contained" onClick={() => void copy()}>
            {t('applications.copyLink')}
          </Button>
        )}
        {canWrite && (
          <Button variant="outlined" startIcon={<PersonAddAltRounded />} onClick={onAdd}>
            {t('applications.add')}
          </Button>
        )}
      </Box>
    </Box>
  );
}
