(() => {
    'use strict';

    const I18N = {
        en: {
            brandSubtitle: 'Web dashboard',
            signedInAs: 'Signed in as',
            console: 'Console',
            logout: 'Log out',
            overview: 'Overview',
            pluginVersion: 'Bootstrap version',
            coreVersion: 'Core version',
            latestRelease: 'Latest release',
            noUpdateKnown: 'Not checked yet',
            upToDate: 'Up to date',
            updateAvailable: 'Update available',
            restartRequired: 'Restart required',
            lastUpdateError: 'Last update error',
            localDashboard: 'Dashboard server',
            serverState: 'Server state',
            serverPaused: 'paused (empty)',
            serverRunning: 'running',
            webDisabled: 'disabled',
            tunnel: 'Tunnel',
            tunnelRunning: 'running',
            tunnelStopped: 'stopped',
            publicUrl: 'Public URL',
            activeSessions: 'Active sessions',
            pendingLinks: 'Pending links',
            notAvailable: '—',
            sections: {
                general: {
                    title: 'General',
                    desc: 'Language and administrator join notifications.'
                },
                server: {
                    title: 'Server',
                    desc: 'Pause the server while no players are connected.'
                },
                updater: {
                    title: 'Updater',
                    desc: 'GitHub release checks, downloads and automatic updates.'
                },
                web: {
                    title: 'Web & tunnel (administrator)',
                    desc: 'Dashboard server and Cloudflare tunnel configuration.',
                    note: 'Read-only here. Edit the web section in config.yml and restart the server to apply changes.'
                }
            },
            fields: {
                language: {
                    label: 'Language',
                    help: 'Language used for messages, commands and this dashboard.'
                },
                'notify-admins-on-join': {
                    label: 'Notify admins on join',
                    help: 'Notify administrators when a new update is known.'
                },
                'pause-when-empty.enabled': {
                    label: 'Pause server when empty',
                    help: 'Pause most server ticking while no players are connected, and resume on join.'
                },
                'pause-when-empty.delay-seconds': {
                    label: 'Pause delay (seconds)',
                    help: 'Seconds without players before the server pauses (minimum 1).'
                },
                'updater.enabled': {
                    label: 'Automatic checks enabled',
                    help: 'Allow periodic GitHub release checks.'
                },
                'updater.repository': {
                    label: 'GitHub repository',
                    help: 'Public repository in owner/name format.'
                },
                'updater.check-on-startup': {
                    label: 'Check on startup',
                    help: 'Run a check shortly after the server starts.'
                },
                'updater.initial-delay-seconds': {
                    label: 'Startup delay (seconds)',
                    help: 'Delay before the startup check runs.'
                },
                'updater.check-interval-minutes': {
                    label: 'Check interval (minutes)',
                    help: 'Time between automatic update checks.'
                },
                'updater.auto-download': {
                    label: 'Auto download',
                    help: 'Download newer releases automatically.'
                },
                'updater.auto-apply': {
                    label: 'Auto apply',
                    help: 'Hot-swap newer releases automatically when possible.'
                },
                'updater.include-prereleases': {
                    label: 'Include pre-releases',
                    help: 'Allow beta/pre-release versions.'
                },
                'web.enabled': {
                    label: 'Dashboard server enabled',
                    help: 'Start the local dashboard HTTP server.'
                },
                'web.bind-address': {
                    label: 'Bind address',
                    help: 'Keep 127.0.0.1 unless you know what you are doing.'
                },
                'web.port': {
                    label: 'Port',
                    help: 'Local port forwarded by the tunnel.'
                },
                'web.link-ttl-minutes': {
                    label: 'Link lifetime (minutes)',
                    help: 'How long a single-use link stays valid.'
                },
                'web.session-ttl-minutes': {
                    label: 'Session idle timeout (minutes)',
                    help: 'Dashboard session expires after this idle time.'
                },
                'web.tunnel.auto-download': {
                    label: 'Auto-download cloudflared',
                    help: 'Download the official cloudflared binary into plugins/Minevanced/tunnel/ when missing.'
                },
                'web.tunnel.cloudflared-path': {
                    label: 'cloudflared executable',
                    help: 'Name on PATH, absolute path, or "auto" to force the managed download.'
                }
            },
            languages: {
                en: 'English',
                fr: 'Français'
            },
            actions: {
                title: 'Actions',
                desc: 'Actions are enabled according to your permissions.',
                reload: 'Reload configuration',
                'update-check': 'Check for updates',
                'update-apply': 'Download & apply update'
            },
            save: 'Save changes',
            saving: 'Saving…',
            saved: 'Settings saved and reloaded.',
            reloaded: 'Configuration reloaded.',
            updateResult: 'Update operation: {message}',
            updateStatus: {
                UP_TO_DATE: 'already up to date ({version})',
                UPDATE_AVAILABLE: 'update {latest} is available',
                DOWNLOADED: 'update {latest} downloaded and ready',
                APPLIED: 'update {latest} applied at runtime',
                RESTART_REQUIRED: 'update {latest} staged, restart required',
                DISABLED: 'updater disabled',
                BUSY: 'another update operation is already running',
                ERROR: 'failed: {detail}'
            },
            errors: {
                unauthorized: 'Your dashboard session is missing or expired.',
                forbidden: 'You do not have permission to do that.',
                csrf_failed: 'Security token is invalid. Reload the page and try again.',
                invalid_value: 'Invalid value.',
                unknown_setting: 'Unknown setting.',
                read_only: 'This setting is read-only in the dashboard.',
                config_write_failed: 'Could not write config.yml.',
                reload_failed: 'Reload failed.',
                update_failed: 'Update failed.',
                update_timeout: 'The update operation timed out.',
                payload_too_large: 'Request is too large.',
                invalid_json: 'Invalid request.',
                invalid_request: 'Invalid request.',
                not_found: 'Not found.',
                default: 'Something went wrong.'
            },
            expiredTitle: 'Dashboard access required',
            expiredBody: 'This dashboard is only accessible through a single-use link generated in-game with /minevanced web. The link is consumed by the first browser that opens it.',
            loggedOutTitle: 'Logged out',
            loggedOut: 'You have been logged out. Run /minevanced web in-game to get a new single-use link.',
            footer: 'Single-use link · browser-bound session · permission-filtered settings'
        },
        fr: {
            brandSubtitle: 'Dashboard web',
            signedInAs: 'Connecté en tant que',
            console: 'Console',
            logout: 'Se déconnecter',
            overview: 'Vue d’ensemble',
            pluginVersion: 'Version bootstrap',
            coreVersion: 'Version noyau',
            latestRelease: 'Dernière release',
            noUpdateKnown: 'Pas encore vérifié',
            upToDate: 'À jour',
            updateAvailable: 'Mise à jour disponible',
            restartRequired: 'Redémarrage requis',
            lastUpdateError: 'Dernière erreur de mise à jour',
            localDashboard: 'Serveur du dashboard',
            serverState: 'État du serveur',
            serverPaused: 'en pause (vide)',
            serverRunning: 'en marche',
            webDisabled: 'désactivé',
            tunnel: 'Tunnel',
            tunnelRunning: 'actif',
            tunnelStopped: 'arrêté',
            publicUrl: 'URL publique',
            activeSessions: 'Sessions actives',
            pendingLinks: 'Liens en attente',
            notAvailable: '—',
            sections: {
                general: {
                    title: 'Général',
                    desc: 'Langue et notifications de connexion des administrateurs.'
                },
                server: {
                    title: 'Serveur',
                    desc: 'Mettre le serveur en pause lorsqu’aucun joueur n’est connecté.'
                },
                updater: {
                    title: 'Updater',
                    desc: 'Vérifications GitHub Releases, téléchargements et mises à jour automatiques.'
                },
                web: {
                    title: 'Web & tunnel (administrateur)',
                    desc: 'Configuration du serveur du dashboard et du tunnel Cloudflare.',
                    note: 'Lecture seule ici. Modifiez la section web dans config.yml puis redémarrez le serveur pour appliquer les changements.'
                }
            },
            fields: {
                language: {
                    label: 'Langue',
                    help: 'Langue des messages, des commandes et de ce dashboard.'
                },
                'notify-admins-on-join': {
                    label: 'Prévenir les admins à la connexion',
                    help: 'Prévient les administrateurs lorsqu’une mise à jour est connue.'
                },
                'pause-when-empty.enabled': {
                    label: 'Pause du serveur si vide',
                    help: 'Met la plupart du serveur en pause sans joueurs connectés, et reprend à la connexion.'
                },
                'pause-when-empty.delay-seconds': {
                    label: 'Délai de pause (secondes)',
                    help: 'Secondes sans joueurs avant la mise en pause (minimum 1).'
                },
                'updater.enabled': {
                    label: 'Vérifications automatiques activées',
                    help: 'Autorise les vérifications périodiques des releases GitHub.'
                },
                'updater.repository': {
                    label: 'Dépôt GitHub',
                    help: 'Dépôt public au format propriétaire/nom.'
                },
                'updater.check-on-startup': {
                    label: 'Vérifier au démarrage',
                    help: 'Lance une vérification peu après le démarrage du serveur.'
                },
                'updater.initial-delay-seconds': {
                    label: 'Délai de démarrage (secondes)',
                    help: 'Délai avant la vérification de démarrage.'
                },
                'updater.check-interval-minutes': {
                    label: 'Intervalle de vérification (minutes)',
                    help: 'Temps entre deux vérifications automatiques.'
                },
                'updater.auto-download': {
                    label: 'Téléchargement automatique',
                    help: 'Télécharge automatiquement les nouvelles releases.'
                },
                'updater.auto-apply': {
                    label: 'Application automatique',
                    help: 'Applique à chaud les nouvelles releases lorsque c’est possible.'
                },
                'updater.include-prereleases': {
                    label: 'Inclure les pré-releases',
                    help: 'Autorise les versions bêta/pré-release.'
                },
                'web.enabled': {
                    label: 'Serveur du dashboard activé',
                    help: 'Démarre le serveur HTTP local du dashboard.'
                },
                'web.bind-address': {
                    label: 'Adresse d’écoute',
                    help: 'Gardez 127.0.0.1 sauf si vous savez ce que vous faites.'
                },
                'web.port': {
                    label: 'Port',
                    help: 'Port local vers lequel le tunnel redirige.'
                },
                'web.link-ttl-minutes': {
                    label: 'Durée de vie du lien (minutes)',
                    help: 'Durée de validité d’un lien à usage unique.'
                },
                'web.session-ttl-minutes': {
                    label: 'Expiration de session (minutes)',
                    help: 'La session du dashboard expire après cette inactivité.'
                },
                'web.tunnel.auto-download': {
                    label: 'Téléchargement auto de cloudflared',
                    help: 'Télécharge le binaire officiel cloudflared dans plugins/Minevanced/tunnel/ s’il est absent.'
                },
                'web.tunnel.cloudflared-path': {
                    label: 'Exécutable cloudflared',
                    help: 'Nom dans le PATH, chemin absolu, ou "auto" pour forcer le binaire téléchargé.'
                }
            },
            languages: {
                en: 'English',
                fr: 'Français'
            },
            actions: {
                title: 'Actions',
                desc: 'Les actions disponibles dépendent de vos permissions.',
                reload: 'Recharger la configuration',
                'update-check': 'Vérifier les mises à jour',
                'update-apply': 'Télécharger et appliquer la mise à jour'
            },
            save: 'Enregistrer',
            saving: 'Enregistrement…',
            saved: 'Paramètres enregistrés et rechargés.',
            reloaded: 'Configuration rechargée.',
            updateResult: 'Opération de mise à jour : {message}',
            updateStatus: {
                UP_TO_DATE: 'déjà à jour ({version})',
                UPDATE_AVAILABLE: 'la mise à jour {latest} est disponible',
                DOWNLOADED: 'mise à jour {latest} téléchargée et prête',
                APPLIED: 'mise à jour {latest} appliquée à chaud',
                RESTART_REQUIRED: 'mise à jour {latest} prête, redémarrage requis',
                DISABLED: 'updater désactivé',
                BUSY: 'une autre opération de mise à jour est déjà en cours',
                ERROR: 'échec : {detail}'
            },
            errors: {
                unauthorized: 'Votre session dashboard est absente ou expirée.',
                forbidden: 'Vous n’avez pas la permission de faire cela.',
                csrf_failed: 'Jeton de sécurité invalide. Rechargez la page et réessayez.',
                invalid_value: 'Valeur invalide.',
                unknown_setting: 'Paramètre inconnu.',
                read_only: 'Ce paramètre est en lecture seule dans le dashboard.',
                config_write_failed: 'Impossible d’écrire config.yml.',
                reload_failed: 'Échec du rechargement.',
                update_failed: 'Échec de la mise à jour.',
                update_timeout: 'L’opération de mise à jour a expiré.',
                payload_too_large: 'La requête est trop volumineuse.',
                invalid_json: 'Requête invalide.',
                invalid_request: 'Requête invalide.',
                not_found: 'Introuvable.',
                default: 'Une erreur est survenue.'
            },
            expiredTitle: 'Accès au dashboard requis',
            expiredBody: 'Ce dashboard est uniquement accessible via un lien à usage unique généré en jeu avec /minevanced web. Le lien est consommé par le premier navigateur qui l’ouvre.',
            loggedOutTitle: 'Déconnecté',
            loggedOut: 'Vous avez été déconnecté. Exécutez /minevanced web en jeu pour obtenir un nouveau lien à usage unique.',
            footer: 'Lien à usage unique · session liée au navigateur · paramètres filtrés par permissions'
        }
    };

    const root = document.getElementById('root');
    const toastEl = document.getElementById('toast');
    let state = null;
    let lang = detectLanguage();
    let toastTimer = null;

    function detectLanguage() {
        return (navigator.language || 'en').toLowerCase().startsWith('fr') ? 'fr' : 'en';
    }

    function lookup(object, path) {
        let current = object;
        for (const part of path.split('.')) {
            if (current && Object.prototype.hasOwnProperty.call(current, part)) {
                current = current[part];
            } else {
                return undefined;
            }
        }
        return current;
    }

    function t(path, vars) {
        let value = lookup(I18N[lang], path);
        if (value === undefined) {
            value = lookup(I18N.en, path);
        }
        if (typeof value !== 'string') {
            return path;
        }
        if (vars) {
            value = value.replace(/\{(\w+)\}/g, (_, key) =>
                vars[key] === undefined || vars[key] === null ? '' : String(vars[key]));
        }
        return value;
    }

    function fieldText(fieldKey, kind) {
        const activeFields = I18N[lang] && I18N[lang].fields;
        const fallbackFields = I18N.en.fields;
        const entry = (activeFields && activeFields[fieldKey]) || (fallbackFields && fallbackFields[fieldKey]);
        if (entry && typeof entry[kind] === 'string') {
            return entry[kind];
        }
        return null;
    }

    function el(tag, className, text) {
        const node = document.createElement(tag);
        if (className) {
            node.className = className;
        }
        if (text !== undefined && text !== null) {
            node.textContent = String(text);
        }
        return node;
    }

    function button(label, className, onClick) {
        const node = el('button', className, label);
        node.type = 'button';
        if (onClick) {
            node.addEventListener('click', onClick);
        }
        return node;
    }

    function badge(text, kind) {
        return el('span', 'badge' + (kind ? ' badge-' + kind : ''), text);
    }

    function showToast(message, isError) {
        if (!toastEl) {
            return;
        }
        toastEl.textContent = message;
        toastEl.className = 'toast' + (isError ? ' error' : '');
        toastEl.hidden = false;
        window.clearTimeout(toastTimer);
        toastTimer = window.setTimeout(() => {
            toastEl.hidden = true;
        }, 5000);
    }

    function hideToast() {
        if (toastEl) {
            toastEl.hidden = true;
        }
    }

    async function api(path, options = {}) {
        const method = (options.method || 'GET').toUpperCase();
        const headers = new Headers(options.headers || {});
        if (options.body !== undefined) {
            headers.set('Content-Type', 'application/json');
        }
        if (state && state.csrfToken && method !== 'GET') {
            headers.set('X-CSRF-Token', state.csrfToken);
        }
        const response = await fetch(path, {
            method,
            headers,
            body: options.body === undefined ? undefined : JSON.stringify(options.body),
            credentials: 'same-origin',
            cache: 'no-store'
        });
        let data = null;
        try {
            data = await response.json();
        } catch (ignored) {
            data = null;
        }
        if (!response.ok) {
            const error = new Error(data && data.message ? data.message : response.statusText);
            error.code = data && data.error ? data.error : 'http_' + response.status;
            error.status = response.status;
            throw error;
        }
        return data;
    }

    function errorMessage(error) {
        if (!error) {
            return t('errors.default');
        }
        const code = error.code || '';
        const localized = lookup(I18N[lang], 'errors.' + code) || lookup(I18N.en, 'errors.' + code);
        if (typeof localized === 'string') {
            const detailedCodes = [
                'invalid_value', 'unknown_setting', 'read_only', 'config_write_failed',
                'reload_failed', 'update_failed', 'update_timeout', 'invalid_json',
                'invalid_request', 'payload_too_large'
            ];
            if (error.message && detailedCodes.includes(code)) {
                return localized + ' (' + error.message + ')';
            }
            return localized;
        }
        return error.message || t('errors.default');
    }

    function renderMessage(title, body) {
        root.replaceChildren();
        const panel = el('section', 'message-page');
        panel.append(el('h1', null, title), el('p', null, body));
        root.append(panel);
    }

    function renderSessionExpired() {
        state = null;
        hideToast();
        renderMessage(t('expiredTitle'), t('expiredBody'));
    }

    function stat(label, value, extraClass) {
        const box = el('div', 'stat');
        box.append(el('span', 'stat-label', label));
        const valueNode = el('span', 'stat-value' + (extraClass ? ' ' + extraClass : ''));
        if (value instanceof Node) {
            valueNode.append(value);
        } else {
            valueNode.textContent = value === null || value === undefined ? t('notAvailable') : String(value);
        }
        box.append(valueNode);
        return box;
    }

    function buildHeader() {
        const header = el('header', 'header');
        const brand = el('div', 'brand');
        brand.append(el('div', 'brand-mark', 'M'));
        const brandText = el('div');
        brandText.append(el('h1', null, 'Minevanced'), el('p', null, t('brandSubtitle')));
        brand.append(brandText);
        header.append(brand);

        const userArea = el('div', 'user-area');
        const chip = el('div', 'user-chip');
        const displayName = state.user.console
            ? t('console') + ' (' + state.user.name + ')'
            : state.user.name;
        const avatar = el('span', 'user-avatar', (state.user.name || '?').slice(0, 1).toUpperCase());
        const userMeta = el('span', 'user-meta');
        userMeta.append(el('small', null, t('signedInAs')), el('strong', null, displayName));
        chip.append(avatar, userMeta);
        userArea.append(chip);

        const logoutButton = button(t('logout'), 'button-danger', logout);
        userArea.append(logoutButton);
        header.append(userArea);
        return header;
    }

    function buildOverviewCard() {
        const card = el('section', 'card card-wide');
        card.append(el('h2', null, t('overview')));
        const stats = el('div', 'stats');

        stats.append(stat(t('pluginVersion'), state.update.pluginVersion));
        stats.append(stat(t('coreVersion'), state.update.currentCoreVersion));

        const latest = state.update.latestVersion;
        if (!latest) {
            stats.append(stat(t('latestRelease'), badge(t('noUpdateKnown'))));
        } else if (state.update.restartRequired) {
            stats.append(stat(t('latestRelease'), badge(t('restartRequired') + ' · ' + latest, 'warn')));
        } else if (state.update.updateAvailable) {
            stats.append(stat(t('latestRelease'), badge(t('updateAvailable') + ' · ' + latest, 'warn')));
        } else {
            stats.append(stat(t('latestRelease'), badge(t('upToDate') + ' · ' + latest, 'ok')));
        }

        if (state.runtime.serverPaused) {
            stats.append(stat(t('serverState'), badge(t('serverPaused'), 'warn')));
        } else {
            stats.append(stat(t('serverState'), badge(t('serverRunning'), 'ok')));
        }

        if (state.runtime.webEnabled) {
            stats.append(stat(t('localDashboard'), ':' + state.runtime.webPort));
        } else {
            stats.append(stat(t('localDashboard'), badge(t('webDisabled'))));
        }

        if (state.runtime.tunnelRunning) {
            stats.append(stat(t('tunnel'), badge(t('tunnelRunning'), 'ok')));
        } else {
            stats.append(stat(t('tunnel'), badge(t('tunnelStopped'))));
        }

        if (state.runtime.tunnelUrl) {
            const link = el('a', null, state.runtime.tunnelUrl);
            link.href = state.runtime.tunnelUrl;
            link.target = '_blank';
            link.rel = 'noopener noreferrer';
            stats.append(stat(t('publicUrl'), link));
        }

        stats.append(stat(t('activeSessions'), state.runtime.activeSessions));
        stats.append(stat(t('pendingLinks'), state.runtime.pendingLinks));

        if (state.update.lastError) {
            stats.append(stat(t('lastUpdateError'), state.update.lastError, 'danger-text'));
        }

        card.append(stats);
        return card;
    }

    function setFormError(errorEl, message) {
        errorEl.textContent = message;
        errorEl.hidden = false;
    }

    function buildSectionCard(section) {
        const card = el('section', 'card');
        card.append(el('h2', null, t('sections.' + section.id + '.title')));
        card.append(el('p', 'card-desc', t('sections.' + section.id + '.desc')));
        if (section.note) {
            card.append(el('div', 'card-note', t(section.note)));
        }

        const form = el('form');
        const grid = el('div', 'field-grid');
        const entries = [];

        for (const field of section.fields || []) {
            const wrap = el('div', 'field');
            const inputId = 'field-' + field.key.replace(/[^a-zA-Z0-9_-]/g, '-');
            const labelText = fieldText(field.key, 'label') || field.key;
            const helpText = fieldText(field.key, 'help');
            let input;

            if (field.type === 'boolean') {
                wrap.classList.add('field-toggle');
                input = el('input');
                input.type = 'checkbox';
                input.id = inputId;
                input.name = field.key;
                input.checked = Boolean(field.value);
                input.disabled = !section.editable;

                const toggleText = el('div', 'toggle-text');
                const label = el('label', null, labelText);
                label.htmlFor = inputId;
                toggleText.append(label);
                if (helpText) {
                    toggleText.append(el('span', 'help', helpText));
                }
                wrap.append(input, toggleText);
            } else {
                const label = el('label', null, labelText);
                label.htmlFor = inputId;
                wrap.append(label);

                if (field.type === 'select') {
                    input = el('select');
                    for (const option of field.options || []) {
                        const optionNode = el('option', null,
                            field.key === 'language' ? t('languages.' + option) : option);
                        optionNode.value = option;
                        if (option === field.value) {
                            optionNode.selected = true;
                        }
                        input.append(optionNode);
                    }
                } else {
                    input = el('input');
                    input.type = field.type === 'number' ? 'number' : 'text';
                    if (field.type === 'number') {
                        if (field.min !== undefined) {
                            input.min = String(field.min);
                        }
                        if (field.max !== undefined) {
                            input.max = String(field.max);
                        }
                        input.step = '1';
                        input.value = String(field.value);
                    } else {
                        input.value = field.value === null || field.value === undefined ? '' : String(field.value);
                    }
                }
                input.id = inputId;
                input.name = field.key;
                input.autocomplete = 'off';
                input.disabled = !section.editable;
                wrap.append(input);
                if (helpText) {
                    wrap.append(el('span', 'help', helpText));
                }
            }

            entries.push({ field, input });
            grid.append(wrap);
        }

        form.append(grid);

        if (section.editable) {
            const footer = el('div', 'form-actions');
            const errorEl = el('div', 'form-error');
            errorEl.hidden = true;
            const saveButton = el('button', 'button-primary', t('save'));
            saveButton.type = 'submit';
            footer.append(errorEl, saveButton);
            form.append(footer);

            form.addEventListener('submit', async (event) => {
                event.preventDefault();
                errorEl.hidden = true;
                const values = {};
                for (const entry of entries) {
                    const field = entry.field;
                    const input = entry.input;
                    if (field.type === 'boolean') {
                        values[field.key] = input.checked;
                    } else if (field.type === 'number') {
                        const parsed = Number(input.value);
                        if (input.value.trim() === '' || !Number.isInteger(parsed)) {
                            setFormError(errorEl, t('errors.invalid_value'));
                            return;
                        }
                        values[field.key] = parsed;
                    } else {
                        values[field.key] = input.value;
                    }
                }

                saveButton.disabled = true;
                saveButton.textContent = t('saving');
                try {
                    const updated = await api('/api/settings', { method: 'POST', body: { values } });
                    state = updated;
                    lang = I18N[updated.language] ? updated.language : 'en';
                    document.documentElement.lang = lang;
                    renderDashboard();
                    showToast(t('saved'));
                } catch (error) {
                    if (error.status === 401) {
                        renderSessionExpired();
                        return;
                    }
                    saveButton.disabled = false;
                    saveButton.textContent = t('save');
                    setFormError(errorEl, errorMessage(error));
                }
            });
        }

        card.append(form);
        return card;
    }

    function formatUpdateResult(result) {
        let message;
        if (result.status === 'UP_TO_DATE') {
            message = t('updateStatus.UP_TO_DATE', { version: result.currentVersion || '?' });
        } else if (result.status === 'UPDATE_AVAILABLE') {
            message = t('updateStatus.UPDATE_AVAILABLE', { latest: result.latestVersion || '?' });
        } else if (result.status === 'DOWNLOADED') {
            message = t('updateStatus.DOWNLOADED', { latest: result.latestVersion || '?' });
        } else if (result.status === 'APPLIED') {
            message = t('updateStatus.APPLIED', { latest: result.latestVersion || '?' });
        } else if (result.status === 'RESTART_REQUIRED') {
            message = t('updateStatus.RESTART_REQUIRED', { latest: result.latestVersion || '?' });
        } else if (result.status === 'DISABLED') {
            message = t('updateStatus.DISABLED');
        } else if (result.status === 'BUSY') {
            message = t('updateStatus.BUSY');
        } else if (result.status === 'ERROR') {
            message = t('updateStatus.ERROR', { detail: result.detail || '?' });
        } else {
            message = result.status || '?';
        }
        return t('updateResult', { message });
    }

    async function runAction(id, buttons) {
        buttons.forEach((b) => {
            b.disabled = true;
        });
        try {
            if (id === 'reload') {
                await api('/api/actions/reload', { method: 'POST' });
                const updated = await api('/api/dashboard', { method: 'GET' });
                state = updated;
                lang = I18N[updated.language] ? updated.language : 'en';
                document.documentElement.lang = lang;
                renderDashboard();
                showToast(t('reloaded'));
                return;
            }

            const result = await api('/api/actions/' + id, { method: 'POST' });
            const message = formatUpdateResult(result);
            const updated = await api('/api/dashboard', { method: 'GET' });
            state = updated;
            lang = I18N[updated.language] ? updated.language : 'en';
            document.documentElement.lang = lang;
            renderDashboard();
            showToast(message, result.status === 'ERROR');
        } catch (error) {
            if (error.status === 401) {
                renderSessionExpired();
                return;
            }
            showToast(errorMessage(error), true);
            if (buttons.length > 0 && document.body.contains(buttons[0])) {
                buttons.forEach((b) => {
                    b.disabled = false;
                });
            }
        }
    }

    function buildActionsCard() {
        const card = el('section', 'card card-wide');
        card.append(el('h2', null, t('actions.title')));
        card.append(el('p', 'card-desc', t('actions.desc')));
        const row = el('div', 'actions-grid');
        const buttons = [];
        for (const action of state.actions || []) {
            const className = action.id === 'update-apply' ? 'button-primary' : '';
            const actionButton = button(t('actions.' + action.id), className,
                () => runAction(action.id, buttons));
            buttons.push(actionButton);
            row.append(actionButton);
        }
        card.append(row);
        return card;
    }

    async function logout() {
        try {
            await api('/api/logout', { method: 'POST' });
        } catch (error) {
            if (error.status !== 401) {
                showToast(errorMessage(error), true);
                return;
            }
        }
        state = null;
        hideToast();
        renderMessage(t('loggedOutTitle'), t('loggedOut'));
    }

    function renderDashboard() {
        root.replaceChildren();
        root.append(buildHeader());
        const grid = el('div', 'grid');
        grid.append(buildOverviewCard());
        for (const section of state.sections || []) {
            grid.append(buildSectionCard(section));
        }
        if ((state.actions || []).length > 0) {
            grid.append(buildActionsCard());
        }
        root.append(grid);
        root.append(el('div', 'footer', t('footer')));
    }

    async function init() {
        lang = detectLanguage();
        try {
            const data = await api('/api/dashboard', { method: 'GET' });
            state = data;
            lang = I18N[data.language] ? data.language : 'en';
            document.documentElement.lang = lang;
            renderDashboard();
        } catch (error) {
            if (error.status === 401) {
                renderMessage(t('expiredTitle'), t('expiredBody'));
            } else {
                renderMessage(t('expiredTitle'), errorMessage(error));
            }
        }
    }

    init();
})();
