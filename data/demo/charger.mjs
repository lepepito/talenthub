#!/usr/bin/env node
/**
 * Charge le jeu de démonstration dans une plateforme vide, par l'API publique, comme le feraient de
 * vrais utilisateurs : deux entreprises, leurs équipes, leurs offres, des candidatures avec leurs CV,
 * puis un début de recrutement (pipeline, évaluations, entretien, décision, test, cabinet et client).
 *
 *   node data/demo/charger.mjs                                  # Docker Compose (localhost:3000)
 *   API_URL=http://localhost:8080 node data/demo/charger.mjs    # API seule
 *
 * DEMO_PASSWORD fixe le mot de passe des comptes ; il est obligatoire hors du poste local.
 */
import { readFile } from 'node:fs/promises';
import { setTimeout as sleep } from 'node:timers/promises';

const API_URL = (process.env.API_URL ?? 'http://localhost:3000').replace(/\/$/, '');
const LOCAL = ['localhost', '127.0.0.1', '[::1]'].includes(new URL(API_URL).hostname);
const PASSWORD = process.env.DEMO_PASSWORD || (LOCAL ? 'demo-talenthub-2026' : '');
const TYPES = {
  pdf: 'application/pdf',
  docx: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  png: 'image/png',
};
/** Candidatures envoyées par le site carrière, limité à 30 par heure et par adresse ; le reste passe par les partenaires. */
const PUBLIC_APPLICATIONS = 20;

if (!PASSWORD) {
  console.error('Hors du poste local, définissez DEMO_PASSWORD (au moins 10 caractères).');
  process.exit(1);
}

class RateLimited extends Error {}

/** @param wait attendre quand la plateforme dit de patienter un peu (sinon l'erreur remonte) */
async function api(token, method, path, body, { wait: patient = true } = {}) {
  for (;;) {
    const form = body instanceof FormData;
    const response = await fetch(`${API_URL}/api/v1${path}`, {
      method,
      headers: {
        'X-Requested-With': 'talenthub',
        ...(token && { Authorization: `Bearer ${token}` }),
        ...(body !== undefined && !form && { 'Content-Type': 'application/json' }),
      },
      body: body === undefined || form ? body : JSON.stringify(body),
    });
    if (response.status === 429) {
      const seconds = Number(response.headers.get('retry-after') ?? 60);
      if (!patient || seconds > 60) {
        throw new RateLimited(
          `Limite de débit atteinte (${path}, réessayer dans ${seconds} s). ` +
            'Pour recharger plusieurs fois, lancez la plateforme avec RATE_LIMIT_ENABLED=false.',
        );
      }
      await sleep(seconds * 1000);
      continue;
    }
    const text = await response.text();
    if (!response.ok) {
      throw new Error(`${method} ${path} : ${response.status} ${text.slice(0, 300)}`);
    }
    return text ? JSON.parse(text) : undefined;
  }
}

const login = async (email) => (await api(null, 'POST', '/auth/login', { email, password: PASSWORD })).accessToken;

const inDays = (days) => new Date(Date.now() + days * 86_400_000).toISOString().slice(0, 10);

async function createCompany(definition) {
  const { admin } = definition;
  const session = await api(null, 'POST', '/auth/register', {
    companyName: definition.nom,
    companyType: definition.type,
    fullName: admin.nom,
    email: admin.email,
    password: PASSWORD,
    locale: 'fr',
    timezone: 'Africa/Casablanca',
  });
  const token = session.accessToken;
  const members = { [admin.cle]: { id: session.user.id, email: admin.email } };
  for (const member of definition.equipe ?? []) {
    const user = await api(token, 'POST', '/users', {
      fullName: member.nom,
      email: member.email,
      role: member.role,
      password: PASSWORD,
      locale: 'fr',
    });
    members[member.cle] = { id: user.id, email: member.email };
  }
  return { ...definition, token, slug: session.company.slug, members, clientIds: {}, offers: {} };
}

/** Le site carrière aux couleurs de l'entreprise : logo, couleur et présentation dans chaque langue. */
async function brandCareerSite({ token, site }) {
  const current = await api(token, 'GET', '/company');
  const { fr, ...translations } = site.presentation;
  await api(token, 'PUT', '/company', {
    name: current.name,
    defaultLocale: current.defaultLocale,
    timezone: current.timezone,
    retentionMonths: current.retentionMonths,
    brandColor: site.couleur,
    careerIntro: fr,
    careerLocales: Object.keys(site.presentation),
    careerTranslations: translations,
  });
  const logo = new FormData();
  logo.set('logo', new Blob([await readFile(new URL(site.logo, import.meta.url))], { type: TYPES.png }), site.logo);
  await api(token, 'PUT', '/company/logo', logo);
}

async function createOffers(company) {
  for (const name of company.clients ?? []) {
    company.clientIds[name] = (await api(company.token, 'POST', '/clients', { name })).id;
  }
  for (const definition of company.offres) {
    const { cle, responsable, client, etat, profils, parcours, partage, ...fields } = definition;
    const offer = await api(company.token, 'POST', '/offers', {
      language: 'fr',
      ...fields,
      managerId: responsable ? company.members[responsable].id : undefined,
      clientId: client ? company.clientIds[client] : undefined,
    });
    if (etat !== 'brouillon') {
      await api(company.token, 'POST', `/offers/${offer.id}/publish`);
    }
    if (etat === 'close') {
      await api(company.token, 'POST', `/offers/${offer.id}/close`);
    }
    company.offers[cle] = { ...offer, definition, expected: 0 };
  }
}

/** Répartit les candidats entre les offres, dans l'ordre du scénario, selon leur profil. */
function dispatch(companies, candidates) {
  const remaining = [...candidates];
  const plan = [];
  for (const company of companies) {
    for (const offer of Object.values(company.offers)) {
      const quotas = { ...offer.definition.profils };
      for (let i = 0; i < remaining.length; ) {
        const candidate = remaining[i];
        if (quotas[candidate.profil] > 0) {
          quotas[candidate.profil] -= 1;
          remaining.splice(i, 1);
          offer.expected += 1;
          plan.push({ company, offer, candidate });
        } else {
          i += 1;
        }
      }
    }
  }
  return plan;
}

function applicationFor(offer, candidate, index) {
  const answers = {};
  for (const question of offer.questions) {
    if (question.type === 'YES_NO') answers[question.id] = candidate.ville === 'Agadir' ? 'no' : 'yes';
    if (question.type === 'NUMBER') answers[question.id] = String(Math.floor(candidate.moisExperience / 12));
  }
  const months = candidate.moisExperience;
  return {
    firstName: candidate.prenom,
    lastName: candidate.nom,
    email: candidate.email,
    phone: candidate.telephone,
    city: candidate.ville,
    answers,
    consent: true,
    // La plupart acceptent de rester dans le vivier : sans cet accord, on ne peut pas les y ajouter.
    talentPool: index % 3 !== 0,
    locale: candidate.langueCv,
    expectedSalary: candidate.pretentions,
    availability: ['IMMEDIATE', 'ONE_MONTH', 'THREE_MONTHS'][index % 3],
    // Questionnaire d'équité, facultatif : une personne sur quatre ne répond pas.
    gender: index % 4 === 3 ? undefined : candidate.genre,
    ageRange: index % 4 === 3 ? undefined : months < 24 ? 'UNDER_25' : months < 84 ? 'FROM_25' : 'FROM_35',
  };
}

async function sendApplications(plan) {
  const keys = {};
  for (const { company } of plan) {
    keys[company.cle] ??= {
      job: (await api(company.token, 'POST', '/api-keys', { name: 'Site emploi partenaire', channel: 'JOB_BOARD' })).secret,
      referral: (await api(company.token, 'POST', '/api-keys', { name: 'Cooptation interne', channel: 'REFERRAL' })).secret,
    };
  }
  let publicCount = 0;
  let siteOpen = true;
  for (const [index, { company, offer, candidate }] of plan.entries()) {
    const application = applicationFor(offer, candidate, index);
    const cv = await readFile(new URL(`cv/${candidate.fichier}`, import.meta.url));
    const type = TYPES[candidate.fichier.split('.').pop()];
    const form = () => {
      const data = new FormData();
      data.append('application', new Blob([JSON.stringify(application)], { type: 'application/json' }));
      data.append('cv', new Blob([cv], { type }), candidate.fichier);
      return data;
    };
    // Les premières candidatures, celles de l'offre Java, passent par le site carrière : seules elles
    // peuvent donner l'accord pour le vivier.
    if (siteOpen && publicCount < PUBLIC_APPLICATIONS) {
      application.source = [undefined, 'linkedin', 'rekrute'][index % 3];
      try {
        await api(null, 'POST', `/public/companies/${company.slug}/offers/${offer.slug}/applications`, form(), {
          wait: false,
        });
        publicCount += 1;
        continue;
      } catch (error) {
        if (!(error instanceof RateLimited)) throw error;
        // La limite horaire du site carrière est atteinte : le reste passe par les partenaires.
        siteOpen = false;
        delete application.source;
      }
    }
    const key = index % 7 === 1 ? keys[company.cle].referral : keys[company.cle].job;
    await api(key, 'POST', `/integrations/offers/${offer.slug}/applications`, form());
  }
  console.log(`  ${plan.length} candidatures envoyées (${publicCount} par le site carrière)`);
}

/** L'analyse des CV est faite en tâche de fond : on attend les scores avant de faire avancer les dossiers. */
async function waitForScores(companies) {
  const deadline = Date.now() + 5 * 60_000;
  for (const company of companies) {
    for (const offer of Object.values(company.offers)) {
      for (;;) {
        offer.board = await api(company.token, 'GET', `/offers/${offer.id}/applications`);
        const done = offer.board.applications.filter((card) => card.score !== null).length;
        if (done >= offer.expected) break;
        if (Date.now() > deadline) {
          console.warn(`  ${offer.title} : ${done}/${offer.expected} candidatures analysées, on continue`);
          break;
        }
        await sleep(3000);
      }
      offer.ranked = [...offer.board.applications].sort((a, b) => (b.score ?? -1) - (a.score ?? -1));
    }
  }
}

/** Fait avancer les meilleurs dossiers, écarte les derniers, selon « parcours » dans le scénario. */
async function movePipelines(company) {
  for (const offer of Object.values(company.offers)) {
    const plan = offer.definition.parcours;
    offer.stages = {};
    if (!plan) continue;
    let next = 0;
    for (const kind of ['HIRED', 'OFFER', 'INTERVIEW', 'TEST', 'PHONE']) {
      const cards = offer.ranked.slice(next, next + (plan[kind] ?? 0));
      next += cards.length;
      offer.stages[kind] = cards;
      if (cards.length) {
        const stage = offer.board.stages.find((s) => s.kind === kind);
        await api(company.token, 'POST', '/applications/move', { ids: cards.map((c) => c.id), stageId: stage.id });
      }
    }
    const rejected = offer.ranked.slice(next).slice(-(plan.rejets ?? 0));
    if (plan.rejets && rejected.length) {
      await api(company.token, 'POST', '/applications/reject', {
        ids: rejected.map((c) => c.id),
        reason: 'MISSING_SKILLS',
        comment: 'Profil intéressant, mais trop éloigné des compétences attendues.',
        sendEmail: true,
      });
    }
  }
}

/** Ce qu'une équipe fait au fil des jours : étiquettes, vivier, notes, message, dépenses. */
async function collaborate(atlas) {
  const { java, front } = atlas.offers;
  const strong = [...java.ranked.slice(0, 6), ...front.ranked.slice(0, 2)];
  await api(atlas.token, 'POST', '/candidates/tags', {
    candidateIds: strong.map((c) => c.candidateId),
    tags: ['à suivre'],
  });
  await api(atlas.token, 'POST', '/candidates/tags', {
    candidateIds: java.ranked.slice(0, 4).map((c) => c.candidateId),
    tags: ['Spring'],
  });
  const pool = await api(atlas.token, 'POST', '/pools', {
    name: 'Vivier Java',
    description: 'Profils Java à recontacter pour les prochains postes.',
  });
  // Le vivier n'accepte que les personnes qui ont donné leur accord ; les autres sont écartées.
  await api(atlas.token, 'POST', `/pools/${pool.id}/members`, {
    candidateIds: java.ranked.slice(0, 8).map((c) => c.candidateId),
  });

  const first = java.ranked[0];
  const note = new FormData();
  note.append(
    'note',
    new Blob([JSON.stringify({ body: 'Très bon échange au téléphone, projet Spring Boot en production.' })], {
      type: 'application/json',
    }),
  );
  await api(atlas.token, 'POST', `/applications/${first.id}/notes`, note);
  await api(atlas.token, 'POST', `/applications/${first.id}/messages`, {
    subject: 'La suite de votre candidature',
    body: `Bonjour ${first.firstName},\n\nVotre profil nous intéresse beaucoup. Nous revenons vers vous cette semaine.\n\nYasmine`,
  });

  for (const [source, label, amount] of [
    ['JOB_BOARD', 'Annonce sur un site d’emploi', 1500],
    ['SOCIAL_NETWORK', 'Campagne sur les réseaux sociaux', 900],
  ]) {
    await api(atlas.token, 'POST', '/expenses', { source, label, amount, spentOn: inDays(-7) });
  }
}

async function evaluate(atlas) {
  const { java } = atlas.offers;
  const stage = java.board.stages.find((s) => s.kind === 'INTERVIEW');
  const scorecard = await api(atlas.token, 'PUT', `/offers/${java.id}/stages/${stage.id}/scorecard`, {
    criteria: [
      { label: 'Java et Spring', weight: 5 },
      { label: 'Conception d’API', weight: 3 },
      { label: 'Communication', weight: 2 },
    ],
  });
  const candidate = java.stages.INTERVIEW[0];
  const opinions = [
    ['karim', [4, 3, 3], 'YES', 'Maîtrise réelle de Spring, des réponses précises.'],
    ['omar', [3, 3, 4], 'STRONG_YES', 'Clair, curieux, bonne écoute.'],
  ];
  for (const [who, scores, recommendation, comment] of opinions) {
    const token = await login(atlas.members[who].email);
    await api(token, 'POST', `/applications/${candidate.id}/evaluations/${stage.id}/submit`, {
      ratings: scorecard.criteria.map((criterion, i) => ({ criterionId: criterion.id, score: scores[i] })),
      comment,
      recommendation,
    });
  }
}

async function planInterview(atlas) {
  const candidate = atlas.offers.java.stages.INTERVIEW[1];
  const participants = [
    { userId: atlas.members.karim.id, mandatory: true },
    { userId: atlas.members.omar.id, mandatory: false },
  ];
  const suggestions = await api(atlas.token, 'POST', `/applications/${candidate.id}/interviews/suggestions`, {
    participants,
    durationMinutes: 60,
    from: inDays(1),
    days: 10,
  });
  const slots = suggestions.slots.filter((slot) => slot.recommended).slice(0, 3);
  await api(atlas.token, 'POST', `/applications/${candidate.id}/interviews`, {
    participants,
    mode: 'VIDEO',
    durationMinutes: 60,
    note: 'Un échange sur vos projets, puis un petit exercice de conception.',
    slots: (slots.length ? slots : suggestions.slots.slice(0, 3)).map((slot) => slot.start),
  });
}

/** Une décision d'équipe en cours, pour la personne à qui l'on s'apprête à faire une proposition. */
async function openDecision(atlas) {
  const candidate = atlas.offers.java.stages.OFFER[0];
  const decision = await api(atlas.token, 'POST', `/applications/${candidate.id}/decision`, {
    participantIds: [atlas.members.yasmine.id, atlas.members.karim.id],
    question: 'Lui proposons-nous le poste à 16 000 DH ?',
  });
  const karim = await login(atlas.members.karim.email);
  await api(karim, 'PUT', `/decisions/${decision.id}/vote`, { choice: 'FAVOR', comment: 'Oui, sans hésiter.' });
}

async function sendAssessment(atlas) {
  const assessment = await api(atlas.token, 'POST', '/assessments', {
    title: 'Les bases de Java et Spring',
    instructions: 'Vingt minutes, sans aide extérieure. Répondez à toutes les questions.',
    language: 'fr',
    durationMinutes: 20,
    passScore: 60,
    questions: [
      {
        type: 'SINGLE_CHOICE',
        prompt: 'Quelle annotation déclare un contrôleur REST avec Spring ?',
        points: 2,
        options: [
          { label: '@RestController', correct: true },
          { label: '@Repository', correct: false },
          { label: '@Entity', correct: false },
        ],
      },
      {
        type: 'MULTIPLE_CHOICE',
        prompt: 'Quelles collections Java refusent les doublons ?',
        points: 3,
        options: [
          { label: 'HashSet', correct: true },
          { label: 'ArrayList', correct: false },
          { label: 'TreeSet', correct: true },
        ],
      },
      { type: 'OPEN', prompt: 'Comment testez-vous un service qui appelle une API externe ?', points: 5 },
    ],
  });
  for (const card of atlas.offers.java.stages.TEST ?? []) {
    await api(atlas.token, 'POST', `/applications/${card.id}/assessments`, { assessmentId: assessment.id, validDays: 14 });
  }
}

/** Une offre attend la validation de la direction. Les règles sont posées après les autres publications. */
async function requestApproval(atlas) {
  await api(atlas.token, 'PUT', '/offer-approval-rules', {
    steps: [{ name: 'Direction', approverId: atlas.members.yasmine.id }],
  });
  const omar = await login(atlas.members.omar.email);
  await api(omar, 'POST', `/offers/${atlas.offers.produit.id}/approval`, {
    note: 'Poste prévu au budget 2027.',
    budget: 420000,
  });
}

/** Le cabinet invite son client, qui accepte ; un profil attend l'accord de la personne avant d'être transmis. */
async function shareWithClient(oasis, atlas) {
  await api(oasis.token, 'POST', `/clients/${oasis.clientIds[atlas.nom]}/invitation`, { address: atlas.slug });
  const [invitation] = await api(atlas.token, 'GET', '/sharing/partnerships');
  await api(atlas.token, 'POST', `/sharing/partnerships/${invitation.id}/accept`);
  const [partnership] = await api(oasis.token, 'GET', '/sharing/partnerships');
  for (const card of oasis.offers.dotnet.ranked.slice(0, oasis.offers.dotnet.definition.partage)) {
    await api(oasis.token, 'POST', `/applications/${card.id}/shares`, {
      partnershipId: partnership.id,
      presentation: 'Profil .NET motivé, disponible rapidement.',
    });
  }
}

async function main() {
  const scenario = JSON.parse(await readFile(new URL('scenario.json', import.meta.url), 'utf8'));
  const candidates = JSON.parse(await readFile(new URL('candidats.json', import.meta.url), 'utf8'));
  const step = (title) => console.log(title);

  step(`Plateforme : ${API_URL}`);
  const companies = [];
  for (const definition of scenario.entreprises) {
    try {
      companies.push(await createCompany(definition));
    } catch (error) {
      if (String(error.message).includes('409')) {
        console.error(`Les données de démonstration sont déjà là (compte ${definition.admin.email}).`);
        process.exit(1);
      }
      throw error;
    }
    if (definition.site) await brandCareerSite(companies.at(-1));
    await createOffers(companies.at(-1));
    step(`  ${definition.nom} : équipe et offres créées`);
  }
  const [atlas, oasis] = companies;

  step('Candidatures');
  await sendApplications(dispatch(companies, candidates));
  step('Analyse des CV (une à deux minutes)');
  await waitForScores(companies);

  step('Recrutement : pipeline, évaluations, entretien, décision, test');
  for (const company of companies) await movePipelines(company);
  await collaborate(atlas);
  await evaluate(atlas);
  await planInterview(atlas);
  await openDecision(atlas);
  await sendAssessment(atlas);
  await requestApproval(atlas);
  await shareWithClient(oasis, atlas);

  console.log(`
Jeu de démonstration chargé. Comptes (mot de passe : ${process.env.DEMO_PASSWORD ? '$DEMO_PASSWORD' : PASSWORD}) :`);
  for (const company of companies) {
    for (const person of [company.admin, ...(company.equipe ?? [])]) {
      console.log(`  ${person.email.padEnd(48)} ${company.nom}, ${person.role ?? 'COMPANY_ADMIN'}`);
    }
  }
}

main().catch((error) => {
  console.error(error.message);
  process.exit(1);
});
