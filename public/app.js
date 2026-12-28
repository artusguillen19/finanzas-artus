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

    // 1. Set current local date (avoids UTC offset shifting to tomorrow)
    function getLocalToday() {
        const now = new Date();
        const y = now.getFullYear();
        const m = String(now.getMonth() + 1).padStart(2, '0');
        const d = String(now.getDate()).padStart(2, '0');
        return `${y}-${m}-${d}`;
    }

    fechaInput.value = getLocalToday();

    // 2. Handle Type Selection
    typeButtons.forEach(btn => {
        btn.addEventListener('click', () => {
            typeButtons.forEach(b => b.classList.remove('active'));
            btn.classList.add('active');
            typeInput.value = btn.dataset.value;
        });
    });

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

    // 3. Fetch Options
    async function fetchOptions() {
        try {
            const response = await fetch('/api/options');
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

    fetchOptions();

    // 4. Handle Form Submit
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
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(formData)
            });

            const result = await response.json();

            if (response.ok) {
                showFeedback(true, '¡Transacción registrada con éxito!');
                form.reset();
                fechaInput.value = getLocalToday();
                typeButtons.forEach(b => b.classList.remove('active'));
                typeInput.value = '';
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
});
