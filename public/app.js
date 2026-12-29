document.addEventListener('DOMContentLoaded', () => {
    const form = document.getElementById('transaction-form');
    const typeButtons = document.querySelectorAll('.type-btn');
    const typeInput = document.getElementById('tipoOperacion');
    const mesSelect = document.getElementById('mesId');
    const catSelect = document.getElementById('categoriaId');
    const fechaInput = document.getElementById('fecha');
    const submitBtn = document.getElementById('submit-btn');
    const feedback = document.getElementById('feedback');
    const feedbackMsg = document.getElementById('feedback-message');
    const feedbackIcon = document.getElementById('feedback-icon');
    const resetBtn = document.getElementById('reset-btn');
    const lockBtn = document.getElementById('lock-btn');

    const pinScreen = document.getElementById('pin-screen');
    const pinForm = document.getElementById('pin-form');
    const pinInput = document.getElementById('pin-input');
    const pinError = document.getElementById('pin-error');
    const pinSubmitBtn = document.getElementById('pin-submit-btn');

    const PIN_STORAGE_KEY = 'finanzas_artus_pin';
    let pinRequired = false;
    let currentPin = localStorage.getItem(PIN_STORAGE_KEY) || '';

    // 1. Set current local date (avoids UTC offset shifting to tomorrow)
    function getLocalToday() {
        const now = new Date();
        const y = now.getFullYear();
        const m = String(now.getMonth() + 1).padStart(2, '0');
        const d = String(now.getDate()).padStart(2, '0');
        return `${y}-${m}-${d}`;
    }

    fechaInput.value = getLocalToday();

    // 2. Handle Type Selection + Android App Shortcut preselection (?tipo=...)
    function selectType(value) {
        typeButtons.forEach(b => {
            b.classList.toggle('active', b.dataset.value === value);
        });
        typeInput.value = value || '';
    }

    typeButtons.forEach(btn => {
        btn.addEventListener('click', () => selectType(btn.dataset.value));
    });

    const shortcutTipo = new URLSearchParams(window.location.search).get('tipo');
    if (shortcutTipo) {
        const match = Array.from(typeButtons).find(b => b.dataset.value === shortcutTipo);
        if (match) selectType(match.dataset.value);
    }

    // 3. Auth helpers (optional APP_PIN)
    function getAuthHeaders(extra = {}) {
        const headers = { ...extra };
        if (currentPin) headers['X-App-Pin'] = currentPin;
        return headers;
    }

    function showPinScreen(errorMsg = '') {
        pinScreen.classList.remove('hidden');
        if (errorMsg) {
            pinError.textContent = errorMsg;
            pinError.classList.remove('hidden');
        } else {
            pinError.classList.add('hidden');
        }
        pinInput.value = '';
        setTimeout(() => pinInput.focus(), 50);
    }

    function hidePinScreen() {
        pinScreen.classList.add('hidden');
        pinError.classList.add('hidden');
    }

    async function verifyPin(pin) {
        const response = await fetch('/api/auth/verify', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ pin })
        });
        return response.ok;
    }

    async function initAuth() {
        try {
            const res = await fetch('/api/auth/status');
            const data = await res.json();
            pinRequired = !!data.required;

            if (!pinRequired) {
                hidePinScreen();
                lockBtn.classList.add('hidden');
                fetchOptions();
                return;
            }

            lockBtn.classList.remove('hidden');

            if (currentPin && await verifyPin(currentPin)) {
                hidePinScreen();
                fetchOptions();
            } else {
                currentPin = '';
                localStorage.removeItem(PIN_STORAGE_KEY);
                showPinScreen();
            }
        } catch (err) {
            console.error('Error checking auth status:', err);
            fetchOptions();
        }
    }

    pinForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        const entered = pinInput.value.trim();
        if (!entered) return;

        pinSubmitBtn.disabled = true;
        pinSubmitBtn.textContent = 'Verificando...';

        try {
            const ok = await verifyPin(entered);
            if (ok) {
                currentPin = entered;
                localStorage.setItem(PIN_STORAGE_KEY, entered);
                hidePinScreen();
                fetchOptions();
            } else {
                showPinScreen('PIN incorrecto. Intenta de nuevo.');
            }
        } catch (err) {
            showPinScreen(`Error de conexión: ${err.message}`);
        } finally {
            pinSubmitBtn.disabled = false;
            pinSubmitBtn.textContent = 'Desbloquear';
        }
    });

    lockBtn.addEventListener('click', () => {
        currentPin = '';
        localStorage.removeItem(PIN_STORAGE_KEY);
        showPinScreen();
    });

    // 4. Populate & Fetch Options
    function populateSelect(selectEl, placeholder, items) {
        selectEl.innerHTML = '';
        const defaultOpt = document.createElement('option');
        defaultOpt.value = '';
        defaultOpt.textContent = placeholder;
        selectEl.appendChild(defaultOpt);

        items.forEach(item => {
            const opt = document.createElement('option');
            opt.value = item.id;
            opt.textContent = item.name;
            selectEl.appendChild(opt);
        });
    }

    async function fetchOptions() {
        try {
            const response = await fetch('/api/options', {
                headers: getAuthHeaders()
            });

            if (response.status === 401) {
                currentPin = '';
                localStorage.removeItem(PIN_STORAGE_KEY);
                showPinScreen('Ingresa tu PIN para continuar.');
                return;
            }

            const data = await response.json();

            if (!response.ok) {
                throw new Error(data.error || `HTTP ${response.status}`);
            }

            populateSelect(mesSelect, 'Selecciona Mes', data.meses || []);
            populateSelect(catSelect, 'Selecciona Categoría', data.categorias || []);
        } catch (error) {
            console.error('Error fetching options:', error);
            populateSelect(mesSelect, 'Error al cargar meses', []);
            populateSelect(catSelect, 'Error al cargar categorías', []);
        }
    }

    // 5. Handle Form Submit
    form.addEventListener('submit', async (e) => {
        e.preventDefault();

        if (!typeInput.value) {
            showFeedback(false, 'Por favor selecciona un Tipo de Operación');
            return;
        }

        const formData = {
            nombre: document.getElementById('nombre').value,
            presupuesto: document.getElementById('presupuesto').value,
            cantidadReal: document.getElementById('cantidadReal').value,
            tipoOperacion: typeInput.value,
            mesId: mesSelect.value,
            categoriaId: catSelect.value,
            fecha: fechaInput.value
        };

        submitBtn.disabled = true;
        submitBtn.textContent = 'Enviando...';

        try {
            const response = await fetch('/api/transactions', {
                method: 'POST',
                headers: getAuthHeaders({ 'Content-Type': 'application/json' }),
                body: JSON.stringify(formData)
            });

            if (response.status === 401) {
                currentPin = '';
                localStorage.removeItem(PIN_STORAGE_KEY);
                showPinScreen('Sesión bloqueada. Ingresa tu PIN.');
                return;
            }

            const result = await response.json();

            if (response.ok) {
                showFeedback(true, '¡Transacción registrada con éxito!');
                form.reset();
                fechaInput.value = getLocalToday();
                selectType('');
            } else {
                const errorDetail = result.error?.message || result.error || 'Error desconocido';
                showFeedback(false, `Error: ${errorDetail}`);
            }
        } catch (error) {
            showFeedback(false, `Error de conexión: ${error.message}`);
        } finally {
            submitBtn.disabled = false;
            submitBtn.textContent = 'Registrar Transacción';
        }
    });

    function showFeedback(success, message) {
        feedback.classList.remove('hidden');
        feedbackMsg.textContent = message;
        feedbackIcon.className = success ? 'success-icon' : 'error-icon';
    }

    resetBtn.addEventListener('click', () => {
        feedback.classList.add('hidden');
    });

    initAuth();
});
