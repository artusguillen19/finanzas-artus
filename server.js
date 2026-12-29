require('dotenv').config();
const crypto = require('crypto');
const path = require('path');
const express = require('express');
const fetch = require('node-fetch');

const app = express();
const publicDir = path.join(__dirname, 'public');

app.use(express.json());
app.use(express.static(publicDir));

app.get('/', (req, res) => {
  res.sendFile(path.join(publicDir, 'index.html'));
});

const NOTION_TOKEN = process.env.NOTION_TOKEN;
const DATABASE_ID = process.env.NOTION_DATABASE_ID;
const MONTHS_DB_ID = process.env.NOTION_MONTHS_DB_ID;
const CATEGORIES_DB_ID = process.env.NOTION_CATEGORIES_DB_ID;
const APP_PIN = (process.env.APP_PIN || '').trim();
const PORT = process.env.PORT || 3000;

function isValidPin(provided) {
  if (!APP_PIN) return true;
  if (typeof provided !== 'string') return false;
  const a = Buffer.from(provided);
  const b = Buffer.from(APP_PIN);
  if (a.length !== b.length) return false;
  return crypto.timingSafeEqual(a, b);
}

function requirePin(req, res, next) {
  if (!APP_PIN) return next();
  const provided = (req.headers['x-app-pin'] || '').toString().trim();
  if (!isValidPin(provided)) {
    return res.status(401).json({ error: 'PIN incorrecto o requerido', pinRequired: true });
  }
  next();
}

const NOTION_HEADERS = {
  'Authorization': `Bearer ${NOTION_TOKEN}`,
  'Content-Type': 'application/json',
  'Notion-Version': '2022-06-28'
};

// Cache resolved property names from the main Notion DB schema so
// invisible spaces (trailing spaces / NBSP) never break POST requests.
let cachedSchema = null;

function normalizeKey(str) {
  return str.replace(/[\s\u00a0]+/g, '').toLowerCase();
}

async function getMainDbPropertyMap() {
  if (cachedSchema) return cachedSchema;

  const response = await fetch(`https://api.notion.com/v1/databases/${DATABASE_ID}`, {
    headers: NOTION_HEADERS
  });

  if (!response.ok) {
    const err = await response.json().catch(() => ({}));
    throw new Error(err.message || `Notion DB schema error (${response.status})`);
  }

  const db = await response.json();
  const byNormalized = {};
  for (const key of Object.keys(db.properties || {})) {
    byNormalized[normalizeKey(key)] = key;
  }

  cachedSchema = {
    nombre: byNormalized[normalizeKey('Nombre')] || 'Nombre',
    cantidadReal: byNormalized[normalizeKey('Cantidad Real')] || 'Cantidad Real',
    presupuesto: byNormalized[normalizeKey('Presupuesto')] || 'Presupuesto',
    tipoOperacion: byNormalized[normalizeKey('Tipo de Operación')] || 'Tipo de Operación',
    meses: byNormalized[normalizeKey('💰Meses')] || '💰Meses ',
    categorias: byNormalized[normalizeKey('💰Categorías')] || '💰\u00a0Categorías',
    fecha: byNormalized[normalizeKey('Fecha')] || 'Fecha'
  };

  return cachedSchema;
}

function extractTitle(page) {
  const titleProp = Object.values(page.properties || {}).find(p => p.type === 'title');
  const text = titleProp?.title?.map(t => t.plain_text).join('').trim();
  return text || 'Sin nombre';
}

async function checkDatabase(id) {
  if (!id) return { ok: false, error: 'Missing database ID' };
  try {
    const response = await fetch(`https://api.notion.com/v1/databases/${id}`, {
      headers: NOTION_HEADERS
    });
    if (response.ok) {
      const data = await response.json();
      const title = data.title?.map(t => t.plain_text).join('') || '';
      return { ok: true, title };
    }
    const err = await response.json().catch(() => ({}));
    return { ok: false, status: response.status, error: err.message || 'Notion API error' };
  } catch (err) {
    return { ok: false, error: err.message };
  }
}

async function queryAllPages(databaseId) {
  let results = [];
  let startCursor = undefined;

  do {
    const body = startCursor ? { start_cursor: startCursor } : {};
    const response = await fetch(`https://api.notion.com/v1/databases/${databaseId}/query`, {
      method: 'POST',
      headers: NOTION_HEADERS,
      body: JSON.stringify(body)
    });

    const data = await response.json();
    if (!response.ok) {
      throw new Error(data.message || JSON.stringify(data));
    }

    results = results.concat(data.results || []);
    startCursor = data.has_more ? data.next_cursor : undefined;
  } while (startCursor);

  return results;
}

// 1. GET /api/health
app.get('/api/health', async (req, res) => {
  const vars = {
    NOTION_TOKEN: !!NOTION_TOKEN,
    NOTION_DATABASE_ID: !!DATABASE_ID,
    NOTION_MONTHS_DB_ID: !!MONTHS_DB_ID,
    NOTION_CATEGORIES_DB_ID: !!CATEGORIES_DB_ID
  };

  if (!NOTION_TOKEN || !DATABASE_ID || !MONTHS_DB_ID || !CATEGORIES_DB_ID) {
    return res.status(500).json({
      status: 'error',
      message: 'Missing environment variables',
      vars
    });
  }

  const [mainDb, monthsDb, categoriesDb] = await Promise.all([
    checkDatabase(DATABASE_ID),
    checkDatabase(MONTHS_DB_ID),
    checkDatabase(CATEGORIES_DB_ID)
  ]);

  const allOk = mainDb.ok && monthsDb.ok && categoriesDb.ok;

  res.status(allOk ? 200 : 502).json({
    status: allOk ? 'ok' : 'partial_error',
    message: allOk
      ? 'Connection to all Notion databases successful'
      : 'One or more Notion databases could not be accessed',
    pinEnabled: !!APP_PIN,
    vars,
    databases: {
      main: mainDb,
      months: monthsDb,
      categories: categoriesDb
    }
  });
});

// 1b. Auth endpoints (optional APP_PIN protection)
app.get('/api/auth/status', (req, res) => {
  res.json({ required: !!APP_PIN });
});

app.post('/api/auth/verify', (req, res) => {
  if (!APP_PIN) return res.json({ ok: true, required: false });
  const provided = (req.body?.pin || req.headers['x-app-pin'] || '').toString().trim();
  if (!isValidPin(provided)) {
    return res.status(401).json({ ok: false, error: 'PIN incorrecto' });
  }
  res.json({ ok: true, required: true });
});

// 2. GET /api/options
app.get('/api/options', requirePin, async (req, res) => {
  if (!NOTION_TOKEN || !MONTHS_DB_ID || !CATEGORIES_DB_ID) {
    return res.status(500).json({ error: 'Missing Notion configuration for options' });
  }

  try {
    const [monthsPages, catsPages] = await Promise.all([
      queryAllPages(MONTHS_DB_ID),
      queryAllPages(CATEGORIES_DB_ID)
    ]);

    const meses = monthsPages
      .map(page => ({ id: page.id, name: extractTitle(page) }))
      .sort((a, b) => a.name.localeCompare(b.name, 'es'));

    const categorias = catsPages
      .map(page => ({ id: page.id, name: extractTitle(page) }))
      .sort((a, b) => a.name.localeCompare(b.name, 'es'));

    res.json({ meses, categorias });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 3. POST /api/transactions
app.post('/api/transactions', requirePin, async (req, res) => {
  const { nombre, presupuesto, cantidadReal, tipoOperacion, mesId, categoriaId, fecha } = req.body;

  const parsedAmount = parseFloat(cantidadReal);
  const amountMissing = cantidadReal === undefined || cantidadReal === null || cantidadReal === '' || Number.isNaN(parsedAmount);

  if (!nombre?.trim() || amountMissing || !tipoOperacion || !mesId || !categoriaId || !fecha) {
    return res.status(400).json({ error: 'Faltan campos obligatorios o el monto no es válido' });
  }

  try {
    const keys = await getMainDbPropertyMap();

    const properties = {
      [keys.nombre]: {
        title: [{ text: { content: nombre.trim() } }]
      },
      [keys.cantidadReal]: {
        number: parsedAmount
      },
      [keys.tipoOperacion]: {
        select: { name: tipoOperacion }
      },
      [keys.meses]: {
        relation: [{ id: mesId }]
      },
      [keys.categorias]: {
        relation: [{ id: categoriaId }]
      },
      [keys.fecha]: {
        date: { start: fecha }
      }
    };

    if (presupuesto !== undefined && presupuesto !== null && presupuesto !== '') {
      const parsedBudget = parseFloat(presupuesto);
      if (Number.isNaN(parsedBudget)) {
        return res.status(400).json({ error: 'El presupuesto debe ser un número válido' });
      }
      properties[keys.presupuesto] = { number: parsedBudget };
    }

    const response = await fetch('https://api.notion.com/v1/pages', {
      method: 'POST',
      headers: NOTION_HEADERS,
      body: JSON.stringify({
        parent: { database_id: DATABASE_ID },
        properties
      })
    });

    const data = await response.json();

    if (response.ok) {
      res.json({ success: true, data });
    } else {
      res.status(response.status).json({ success: false, error: data });
    }
  } catch (err) {
    res.status(500).json({ success: false, error: err.message });
  }
});

if (require.main === module) {
  app.listen(PORT, '0.0.0.0', () => {
    console.log(`Server running on http://localhost:${PORT}`);
  });
}

module.exports = app;
