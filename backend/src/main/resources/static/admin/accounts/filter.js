// KI-Log Nr. 30
const filter = document.querySelector('#account-filter');
const rows = document.querySelectorAll('.table-wrap tbody tr');
const empty = document.querySelector('.empty-filter');

filter.closest('label').hidden = false;

filter.addEventListener('input', () => {
    const query = filter.value.trim().toLowerCase();
    let shown = 0;

    for (const row of rows) {
        if (row.cells.length < 2) continue;

        const name = row.cells[0].textContent.toLowerCase();
        const email = row.cells[1].textContent.toLowerCase();
        row.hidden = !name.includes(query) && !email.includes(query);
        if (!row.hidden) shown++;
    }
    if (empty) empty.hidden = shown > 0 || rows.length === 0;
});
