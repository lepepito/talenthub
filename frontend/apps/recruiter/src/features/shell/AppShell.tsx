import BookmarksOutlined from '@mui/icons-material/BookmarksOutlined';
import BusinessOutlined from '@mui/icons-material/BusinessOutlined';
import CorporateFareOutlined from '@mui/icons-material/CorporateFareOutlined';
import CreditCardOutlined from '@mui/icons-material/CreditCardOutlined';
import EventAvailableOutlined from '@mui/icons-material/EventAvailableOutlined';
import EventOutlined from '@mui/icons-material/EventOutlined';
import GroupOutlined from '@mui/icons-material/GroupOutlined';
import HandshakeOutlined from '@mui/icons-material/HandshakeOutlined';
import HistoryOutlined from '@mui/icons-material/HistoryOutlined';
import HomeOutlined from '@mui/icons-material/HomeOutlined';
import InsightsOutlined from '@mui/icons-material/InsightsOutlined';
import LogoutOutlined from '@mui/icons-material/LogoutOutlined';
import MailOutlineRounded from '@mui/icons-material/MailOutlineRounded';
import MoveToInboxOutlined from '@mui/icons-material/MoveToInboxOutlined';
import MenuRounded from '@mui/icons-material/MenuRounded';
import PersonSearchOutlined from '@mui/icons-material/PersonSearchOutlined';
import RateReviewOutlined from '@mui/icons-material/RateReviewOutlined';
import SellOutlined from '@mui/icons-material/SellOutlined';
import WorkOutlineRounded from '@mui/icons-material/WorkOutlineRounded';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Divider from '@mui/material/Divider';
import Drawer from '@mui/material/Drawer';
import IconButton from '@mui/material/IconButton';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { NavLink, Outlet, useNavigate } from 'react-router';
import {
  useLogoutMutation,
  useMentionsQuery,
  usePendingApprovalsQuery,
  useCopiesToGradeQuery,
  usePendingVotesQuery,
  usePendingEvaluationsQuery,
  useSharingSummaryQuery,
} from '../../api/api';
import { useAppSelector } from '../../app/store';
import { Highlight } from '../../ui/Highlight';
import { LanguageSelect } from '../../ui/LanguageSelect';
import { Logo } from '../../ui/Logo';
import { SupportBanner } from '../support/SupportBanner';
import { useDueReminders } from '../talent/useDueReminders';

const WIDTH = 248;

export function AppShell() {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);

  return (
    <Box sx={{ display: 'flex', flexDirection: { xs: 'column', md: 'row' }, minHeight: '100vh' }}>
      <Box
        component="header"
        sx={{
          display: { xs: 'flex', md: 'none' },
          alignItems: 'center',
          gap: 1,
          p: 1.5,
          bgcolor: 'background.paper',
          borderBottom: 1,
          borderColor: 'divider',
          '@media print': { display: 'none' },
        }}
      >
        <IconButton onClick={() => setOpen(true)} aria-label={t('nav.menu')}>
          <MenuRounded />
        </IconButton>
        <Logo />
      </Box>

      <Box
        component="aside"
        sx={{
          display: { xs: 'none', md: 'block' },
          width: WIDTH,
          flexShrink: 0,
          position: 'sticky',
          top: 0,
          height: '100vh',
          overflowY: 'auto',
          bgcolor: 'background.paper',
          borderRight: 1,
          borderColor: 'divider',
          '@media print': { display: 'none' },
        }}
      >
        <Navigation />
      </Box>
      <Drawer open={open} onClose={() => setOpen(false)} sx={{ display: { md: 'none' } }}>
        <Box sx={{ width: WIDTH, height: '100%' }}>
          <Navigation onNavigate={() => setOpen(false)} />
        </Box>
      </Drawer>

      <Box
        component="main"
        sx={{ flex: 1, minWidth: 0, px: { xs: 2, md: 5 }, py: { xs: 3, md: 4 }, '@media print': { p: 0 } }}
      >
        <SupportBanner />
        <Outlet />
      </Box>
    </Box>
  );
}

function Navigation({ onNavigate }: { onNavigate?: () => void }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const user = useAppSelector((s) => s.auth.user);
  const company = useAppSelector((s) => s.auth.company);
  const support = useAppSelector((s) => Boolean(s.auth.support));
  const [logout] = useLogoutMutation();
  const platform = user?.role === 'SERVICE_ADMIN';
  // Relu de temps en temps : une demande d'avis doit apparaître sans recharger la page. Ni l'éditeur ni
  // son support n'ont d'avis à donner.
  const { data: pending } = usePendingEvaluationsQuery(undefined, {
    pollingInterval: 60_000,
    skip: platform || support,
  });

  const { data: mentions = [] } = useMentionsQuery(undefined, { pollingInterval: 60_000, skip: platform || support });
  const unreadMentions = mentions.filter((mention) => mention.unread).length;
  const { data: approvals = [] } = usePendingApprovalsQuery(undefined, {
    pollingInterval: 60_000,
    skip: platform || support,
  });
  const { data: votes = [] } = usePendingVotesQuery(undefined, { pollingInterval: 60_000, skip: platform || support });
  const { data: copies = [] } = useCopiesToGradeQuery(undefined, { pollingInterval: 60_000, skip: platform || support });
  const dueReminders = useDueReminders().length;
  const agency = company?.type === 'AGENCY';
  const writer = user?.role === 'COMPANY_ADMIN' || user?.role === 'RECRUITER';
  // Un cabinet tient un carnet de clients ; une entreprise reliée à un cabinet voit les profils proposés.
  const { data: sharing } = useSharingSummaryQuery(undefined, {
    pollingInterval: 60_000,
    skip: platform || !writer || !company || agency,
  });

  const platformLinks = [
    { to: '/plateforme/entreprises', label: t('nav.companies'), icon: BusinessOutlined, visible: true },
    { to: '/plateforme/forfaits', label: t('nav.plans'), icon: SellOutlined, visible: true },
    { to: '/plateforme/journal', label: t('nav.audit'), icon: HistoryOutlined, visible: true },
  ];
  const companyLinks = [
    { to: '/', label: t('nav.home'), icon: HomeOutlined, visible: true, count: unreadMentions + approvals.length + votes.length + copies.length },
    { to: '/pilotage', label: t('nav.dashboard'), icon: InsightsOutlined, visible: true },
    { to: '/offres', label: t('nav.offers'), icon: WorkOutlineRounded, visible: true },
    { to: '/candidats', label: t('nav.candidates'), icon: PersonSearchOutlined, visible: user?.role !== 'HIRING_MANAGER' },
    { to: '/clients', label: t('nav.clients'), icon: HandshakeOutlined, visible: agency && user?.role !== 'HIRING_MANAGER' },
    { to: '/profils-recus', label: t('nav.received'), icon: MoveToInboxOutlined, visible: Boolean(sharing?.receives), count: (sharing?.invitations ?? 0) + (sharing?.newProfiles ?? 0) },
    { to: '/viviers', label: t('nav.pools'), icon: BookmarksOutlined, visible: user?.role !== 'HIRING_MANAGER', count: dueReminders },
    { to: '/entretiens', label: t('nav.interviews'), icon: EventOutlined, visible: true },
    { to: '/avis', label: t('nav.evaluations'), icon: RateReviewOutlined, visible: !support, count: pending?.length },
    { to: '/agenda', label: t('nav.agenda'), icon: EventAvailableOutlined, visible: !support },
    { to: '/modeles', label: t('nav.templates'), icon: MailOutlineRounded, visible: user?.role !== 'HIRING_MANAGER' },
    { to: '/equipe', label: t('nav.team'), icon: GroupOutlined, visible: true },
    { to: '/entreprise', label: t('nav.company'), icon: CorporateFareOutlined, visible: true },
    { to: '/abonnement', label: t('nav.subscription'), icon: CreditCardOutlined, visible: user?.role === 'COMPANY_ADMIN' },
    { to: '/journal', label: t('nav.audit'), icon: HistoryOutlined, visible: user?.role === 'COMPANY_ADMIN' },
  ];
  const links: { to: string; label: string; icon: typeof HomeOutlined; visible: boolean; count?: number }[] =
    platform ? platformLinks : companyLinks;

  const signOut = async () => {
    await logout();
    void navigate('/connexion');
  };

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', minHeight: '100%', p: 2 }}>
      <Box sx={{ px: 1 }}>
        <Logo />
        <Typography variant="body2" color="textSecondary" sx={{ mt: 1 }} noWrap title={company?.name}>
          {company?.name}
        </Typography>
      </Box>

      <Box component="nav" aria-label={t('nav.main')} sx={{ mt: 3, flex: 1 }}>
        <Box component="ul" sx={{ listStyle: 'none', m: 0, p: 0, display: 'grid', gap: 0.25 }}>
          {links
            .filter((link) => link.visible)
            .map(({ to, label, icon: Icon, count }) => (
              <li key={to}>
                <NavLink
                  to={to}
                  end={to === '/'}
                  onClick={onNavigate}
                  style={{ display: 'block', textDecoration: 'none', color: 'inherit', borderRadius: 6 }}
                >
                  {({ isActive }) => (
                    <Box
                      sx={{
                        display: 'flex',
                        alignItems: 'center',
                        gap: 1.5,
                        px: 1,
                        py: 1,
                        borderRadius: 1,
                        fontWeight: isActive ? 700 : 500,
                        color: isActive ? 'text.primary' : 'text.secondary',
                        '&:hover': { bgcolor: 'background.default', color: 'text.primary' },
                      }}
                    >
                      <Icon fontSize="small" />
                      <Typography component="span" sx={{ fontWeight: 'inherit', fontSize: '0.9375rem' }}>
                        {isActive ? <Highlight>{label}</Highlight> : label}
                      </Typography>
                      {!!count && (
                        <Box
                          component="span"
                          sx={{ marginInlineStart: 'auto', minWidth: 22, px: 0.75, borderRadius: 1, bgcolor: 'secondary.main', color: 'secondary.contrastText', fontSize: '0.75rem', fontWeight: 700, textAlign: 'center' }}
                        >
                          {count}
                        </Box>
                      )}
                    </Box>
                  )}
                </NavLink>
              </li>
            ))}
        </Box>
      </Box>

      <Divider sx={{ my: 2 }} />
      <Box sx={{ px: 1, display: 'grid', gap: 1.5, justifyItems: 'start' }}>
        <Box sx={{ minWidth: 0, maxWidth: '100%' }}>
          <Typography variant="subtitle2" noWrap title={user?.email}>
            {user?.fullName}
          </Typography>
          {user && (
            <Typography variant="body2" color="textSecondary">
              {t(`roles.${user.role}`)}
            </Typography>
          )}
        </Box>
        <LanguageSelect />
        {/* Pendant un accès de support, on revient d'abord à sa propre session (bandeau du haut). */}
        {!support && (
          <Button
            color="secondary"
            size="small"
            startIcon={<LogoutOutlined />}
            onClick={() => void signOut()}
            sx={{ ml: -0.5 }}
          >
            {t('nav.logout')}
          </Button>
        )}
      </Box>
    </Box>
  );
}
