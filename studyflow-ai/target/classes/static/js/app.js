(() => {
    const api = "/api";
    const state = { topics: [], filter: "all", query: "" };
    const list = document.querySelector("#task-list");
    const dialog = document.querySelector("#topic-dialog");
    const form = document.querySelector("#topic-form");
    const errorBox = document.querySelector("#form-error");
    const toast = document.querySelector("#toast");
    const scheduleList = document.querySelector("#schedule-list");
    const scheduleMessage = document.querySelector("#schedule-message");
    const scheduleForm = document.querySelector("#schedule-form");
    let editingId = null;
    let currentAssessment = null;
    let toastTimer;

    async function request(url, options = {}) {
        const response = await fetch(url, {
            ...options,
            headers: { "Content-Type": "application/json", ...(options.headers || {}) }
        });
        if (!response.ok) {
            let message = "Não foi possível concluir a operação.";
            try {
                const body = await response.json();
                message = body.message || body.error || message;
            } catch (_) {
                // Mantém a mensagem padrão quando a resposta não contém JSON.
            }
            throw new Error(message);
        }
        return response.status === 204 ? null : response.json();
    }

    function showToast(message, isError = false) {
        toast.textContent = message;
        toast.classList.toggle("error", isError);
        toast.classList.add("visible");
        window.clearTimeout(toastTimer);
        toastTimer = window.setTimeout(() => toast.classList.remove("visible"), 3200);
    }

    function element(tag, className, text) {
        const node = document.createElement(tag);
        if (className) node.className = className;
        if (text !== undefined) node.textContent = text;
        return node;
    }

    function dateLabel(dateValue) {
        if (!dateValue) return null;
        const date = new Date(`${dateValue}T00:00:00`);
        return new Intl.DateTimeFormat("pt-BR", { day: "2-digit", month: "short" }).format(date);
    }

    function isOverdue(topic) {
        if (!topic.dueDate) return false;
        const today = new Date();
        const todayIso = [
            today.getFullYear(),
            String(today.getMonth() + 1).padStart(2, "0"),
            String(today.getDate()).padStart(2, "0")
        ].join("-");
        return topic.dueDate < todayIso;
    }

    function render() {
        const total = state.topics.length;
        const completed = state.topics.filter(topic => topic.completed).length;
        const pending = total - completed;
        const progress = total ? Math.round((completed / total) * 100) : 0;

        document.querySelector("#total-count").textContent = total;
        document.querySelector("#pending-count").textContent = pending;
        document.querySelector("#completed-count").textContent = completed;
        document.querySelector("#progress-value").textContent = progress;
        document.querySelector("#progress-bar").style.width = `${progress}%`;
        document.querySelector("#heading-count").textContent = total;
        document.querySelector("#nav-all").textContent = total;
        document.querySelector("#nav-pending").textContent = pending;
        document.querySelector("#nav-completed").textContent = completed;

        const visibleTopics = state.topics
            .filter(topic => state.filter === "all"
                || (state.filter === "pending" && !topic.completed)
                || (state.filter === "completed" && topic.completed))
            .filter(topic => {
                const query = state.query.trim().toLocaleLowerCase("pt-BR");
                return !query || [topic.title, topic.description, topic.subject]
                    .some(value => value && value.toLocaleLowerCase("pt-BR").includes(query));
            })
            .sort((a, b) => Number(a.completed) - Number(b.completed)
                || compareDates(a.dueDate, b.dueDate)
                || priorityOrder(a.priority) - priorityOrder(b.priority));

        list.replaceChildren();
        if (!visibleTopics.length) {
            const empty = element("div", "empty-state");
            empty.append(element("div", "empty-icon", state.query ? "⌕" : "✦"));
            empty.append(element("h3", "", state.query ? "Nenhum resultado encontrado" : emptyTitle()));
            empty.append(element("p", "", state.query
                ? "Tente buscar por outro nome ou matéria."
                : "Adicione uma tarefa e comece a organizar sua rotina."));
            list.append(empty);
            return;
        }
        visibleTopics.forEach(topic => list.append(createTaskCard(topic)));
    }

    function compareDates(a, b) {
        if (!a && !b) return 0;
        if (!a) return 1;
        if (!b) return -1;
        return a.localeCompare(b);
    }

    function priorityOrder(priority) {
        return ({ ALTA: 0, MEDIA: 1, BAIXA: 2 })[priority] ?? 1;
    }

    function emptyTitle() {
        if (state.filter === "completed") return "Ainda não há tarefas concluídas";
        if (state.filter === "pending") return "Tudo em dia por aqui!";
        return "Seu espaço começa aqui";
    }

    function createTaskCard(topic) {
        const card = element("article", `task-card${topic.completed ? " is-completed" : ""}`);
        const checkbox = element("input", "task-checkbox");
        checkbox.type = "checkbox";
        checkbox.checked = topic.completed;
        checkbox.setAttribute("aria-label", topic.completed ? "Reabrir tarefa" : "Concluir tarefa");
        checkbox.addEventListener("change", () => toggleCompletion(topic));

        const main = element("div", "task-main");
        const titleRow = element("div", "task-title-row");
        titleRow.append(element("h3", "task-title", topic.title));
        main.append(titleRow);
        if (topic.description) main.append(element("p", "task-description", topic.description));

        const meta = element("div", "task-meta");
        if (topic.subject) meta.append(element("span", "task-chip", `▧ ${topic.subject}`));
        const due = dateLabel(topic.dueDate);
        if (due) {
            const dueChip = element("span", `task-chip${isOverdue(topic) && !topic.completed ? " due-overdue" : ""}`, `◷ ${due}`);
            meta.append(dueChip);
        }
        meta.append(element("span", `task-chip priority-chip priority-${topic.priority}`, `● ${priorityLabel(topic.priority)}`));
        meta.append(element("span", "task-chip", `◴ ${topic.estimatedMinutes} min`));
        main.append(meta);

        const actions = element("div", "task-actions");
        const edit = element("button", "icon-button", "✎");
        edit.type = "button";
        edit.setAttribute("aria-label", `Editar ${topic.title}`);
        edit.addEventListener("click", () => openDialog(topic));
        const remove = element("button", "icon-button delete-button", "×");
        remove.type = "button";
        remove.setAttribute("aria-label", `Excluir ${topic.title}`);
        remove.addEventListener("click", () => deleteTopic(topic));
        actions.append(edit, remove);
        card.append(checkbox, main, actions);
        return card;
    }

    function priorityLabel(priority) {
        return ({ ALTA: "Alta", MEDIA: "Média", BAIXA: "Baixa" })[priority] || "Média";
    }

    async function loadTopics() {
        state.topics = await request(`${api}/topics`);
        render();
    }

    async function loadPlan() {
        const plan = await request(`${api}/assistant/plan`);
        document.querySelector("#plan-headline").textContent = plan.headline;
        document.querySelector("#plan-detail").textContent = plan.detail;
    }

    async function loadSchedule() {
        const parameters = new URLSearchParams();
        parameters.set("minutesPerDay", document.querySelector("#daily-minutes-input").value);
        document.querySelectorAll('input[name="studyDays"]:checked').forEach(input => {
            parameters.append("studyDays", input.value);
        });
        const schedule = await request(`${api}/assistant/schedule?${parameters.toString()}`);
        renderSchedule(schedule);
    }

    function renderSchedule(schedule) {
        scheduleList.replaceChildren();
        const plannedMinutes = schedule.days.reduce((total, day) => total + day.totalMinutes, 0);
        scheduleMessage.classList.toggle("warning", schedule.unscheduledTopics.length > 0);
        scheduleMessage.textContent = schedule.unscheduledTopics.length
            ? `${plannedMinutes} minutos distribuídos. ${schedule.unscheduledTopics.length} tarefa(s) não couberam nos prazos com o tempo escolhido.`
            : schedule.days.length
                ? `${plannedMinutes} minutos organizados em ${schedule.days.length} dia(s), respeitando seu limite diário.`
                : "Não há tarefas pendentes para incluir no cronograma.";

        schedule.days.forEach(day => {
            const card = element("article", "schedule-day");
            const heading = element("div", "schedule-day-heading");
            const date = new Date(`${day.date}T00:00:00`);
            heading.append(element("h3", "", new Intl.DateTimeFormat("pt-BR", {
                weekday: "long", day: "numeric", month: "long"
            }).format(date)));
            heading.append(element("span", "", `${day.totalMinutes} min`));
            const sessions = element("div", "schedule-sessions");
            day.sessions.forEach(session => {
                const row = element("div", "schedule-session");
                row.append(element("span", "session-marker"));
                const copy = element("div", "session-copy");
                copy.append(element("p", "session-title", session.title));
                if (session.subject) copy.append(element("p", "session-subject", session.subject));
                row.append(copy, element("span", "session-duration", `${session.minutes} min`));
                sessions.append(row);
            });
            card.append(heading, sessions);
            scheduleList.append(card);
        });

        if (schedule.unscheduledTopics.length) {
            const warning = element("section", "unscheduled-list");
            warning.append(element("h3", "", "Tarefas que precisam de mais tempo"));
            schedule.unscheduledTopics.forEach(topic => {
                const item = element("div", "unscheduled-item");
                const description = element("span");
                description.append(element("strong", "", topic.title));
                description.append(document.createTextNode(` — ${topic.reason}`));
                item.append(description, element("span", "", `${topic.remainingMinutes} min`));
                warning.append(item);
            });
            scheduleList.append(warning);
        }
    }

    function openDialog(topic = null) {
        editingId = topic ? topic.id : null;
        currentAssessment = null;
        form.reset();
        errorBox.textContent = "";
        document.querySelector("#assessment-result").hidden = true;
        document.querySelector("#dialog-title").textContent = topic ? "Editar tarefa" : "Nova tarefa";
        document.querySelector("#save-topic-button").innerHTML = topic
            ? "Salvar alterações <span aria-hidden=\"true\">→</span>"
            : "Salvar tarefa <span aria-hidden=\"true\">→</span>";
        document.querySelector("#save-topic-button").disabled = true;
        document.querySelector("#assess-task-button").disabled = false;
        document.querySelector("#assess-task-button").textContent = "✦ Avaliar tarefa";
        document.querySelector("#title-input").value = topic?.title || "";
        document.querySelector("#description-input").value = topic?.description || "";
        document.querySelector("#subject-input").value = topic?.subject === "Geral" ? "" : (topic?.subject || "");
        document.querySelector("#due-date-input").value = topic?.dueDate || "";
        dialog.showModal();
        document.querySelector("#title-input").focus();
    }

    function clearAssessment() {
        if (!currentAssessment) return;
        currentAssessment = null;
        document.querySelector("#assessment-result").hidden = true;
        document.querySelector("#save-topic-button").disabled = true;
        errorBox.textContent = "";
    }

    async function toggleCompletion(topic) {
        try {
            await request(`${api}/topics/${topic.id}/completion`, {
                method: "PATCH",
                body: JSON.stringify({ completed: !topic.completed })
            });
            await Promise.all([loadTopics(), loadPlan(), loadSchedule()]);
            showToast(topic.completed ? "Tarefa reaberta." : "Mais um passo concluído. Muito bem!");
        } catch (error) {
            showToast(error.message, true);
            await loadTopics();
        }
    }

    async function deleteTopic(topic) {
        if (!window.confirm(`Excluir "${topic.title}"? Essa ação não pode ser desfeita.`)) return;
        try {
            await request(`${api}/topics/${topic.id}`, { method: "DELETE" });
            await Promise.all([loadTopics(), loadPlan(), loadSchedule()]);
            showToast("Tarefa excluída.");
        } catch (error) {
            showToast(error.message, true);
        }
    }

    document.querySelector("#add-topic-button").addEventListener("click", () => openDialog());
    document.querySelector("#add-topic-button-secondary").addEventListener("click", () => openDialog());
    document.querySelector("#close-dialog-button").addEventListener("click", () => dialog.close());
    document.querySelector("#cancel-dialog-button").addEventListener("click", () => dialog.close());
    document.querySelector("#assess-task-button").addEventListener("click", async () => {
        if (!form.reportValidity()) return;
        errorBox.textContent = "";
        const button = document.querySelector("#assess-task-button");
        button.disabled = true;
        button.textContent = "Avaliando...";
        try {
            currentAssessment = await request(`${api}/assistant/assess`, {
                method: "POST",
                body: JSON.stringify({
                    title: document.querySelector("#title-input").value.trim(),
                    description: document.querySelector("#description-input").value.trim(),
                    subject: document.querySelector("#subject-input").value.trim() || "Geral",
                    dueDate: document.querySelector("#due-date-input").value
                })
            });
            document.querySelector("#assessment-priority").textContent =
                `Prioridade ${priorityLabel(currentAssessment.priority)}`;
            document.querySelector("#assessment-minutes").textContent =
                `${currentAssessment.estimatedMinutes} minutos estimados`;
            document.querySelector("#assessment-reason").textContent = currentAssessment.reasoning;
            document.querySelector("#assessment-result").hidden = false;
            document.querySelector("#save-topic-button").disabled = false;
            button.textContent = "Reavaliar tarefa";
        } catch (error) {
            currentAssessment = null;
            document.querySelector("#assessment-result").hidden = true;
            document.querySelector("#save-topic-button").disabled = true;
            errorBox.textContent = error.message;
            button.textContent = "✦ Avaliar tarefa";
        } finally {
            button.disabled = false;
        }
    });
    document.querySelector("#refresh-plan-button").addEventListener("click", async () => {
        try {
            await loadPlan();
            showToast("Sugestão atualizada.");
        } catch (error) {
            showToast(error.message, true);
        }
    });

    scheduleForm.addEventListener("submit", async event => {
        event.preventDefault();
        const selectedDays = document.querySelectorAll('input[name="studyDays"]:checked');
        if (!selectedDays.length) {
            scheduleMessage.classList.add("warning");
            scheduleMessage.textContent = "Selecione pelo menos um dia da semana.";
            return;
        }
        const button = document.querySelector("#generate-schedule-button");
        button.disabled = true;
        scheduleMessage.classList.remove("warning");
        scheduleMessage.textContent = "Organizando suas tarefas...";
        try {
            await loadSchedule();
        } catch (error) {
            scheduleMessage.classList.add("warning");
            scheduleMessage.textContent = error.message;
        } finally {
            button.disabled = false;
        }
    });

    document.querySelectorAll("[data-filter]").forEach(button => {
        button.addEventListener("click", () => {
            state.filter = button.dataset.filter;
            document.querySelectorAll("[data-filter]").forEach(item => item.classList.toggle("active", item === button));
            render();
        });
    });

    document.querySelector("#search-input").addEventListener("input", event => {
        state.query = event.target.value;
        render();
    });

    ["#title-input", "#description-input", "#subject-input", "#due-date-input"].forEach(selector => {
        document.querySelector(selector).addEventListener("input", clearAssessment);
        document.querySelector(selector).addEventListener("change", clearAssessment);
    });

    form.addEventListener("submit", async event => {
        event.preventDefault();
        errorBox.textContent = "";
        if (!currentAssessment) {
            errorBox.textContent = "Avalie a tarefa antes de salvá-la.";
            return;
        }
        const payload = {
            title: document.querySelector("#title-input").value.trim(),
            description: document.querySelector("#description-input").value.trim(),
            subject: document.querySelector("#subject-input").value.trim() || "Geral",
            dueDate: document.querySelector("#due-date-input").value || null,
            priority: currentAssessment.priority,
            estimatedMinutes: currentAssessment.estimatedMinutes
        };
        const saveButton = document.querySelector("#save-topic-button");
        saveButton.disabled = true;
        try {
            await request(editingId ? `${api}/topics/${editingId}` : `${api}/topics`, {
                method: editingId ? "PUT" : "POST",
                body: JSON.stringify(payload)
            });
            dialog.close();
            await Promise.all([loadTopics(), loadPlan(), loadSchedule()]);
            showToast(
                `${editingId ? "Tarefa atualizada" : "Tarefa adicionada"}: prioridade ${priorityLabel(payload.priority)}, ${payload.estimatedMinutes} min estimados.`
            );
        } catch (error) {
            errorBox.textContent = error.message;
        } finally {
            saveButton.disabled = false;
        }
    });

    document.querySelector("#today-label").textContent = new Intl.DateTimeFormat("pt-BR", {
        weekday: "long", day: "numeric", month: "long"
    }).format(new Date());

    Promise.all([loadTopics(), loadPlan(), loadSchedule()]).catch(error => {
        list.replaceChildren(element("div", "empty-state", `Não foi possível carregar seus estudos: ${error.message}`));
    });
})();