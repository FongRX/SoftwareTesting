document.addEventListener("DOMContentLoaded", () => {
    setupTabs();
    addMedDispatchRec(); // first MDR by default
    loadWeeklyPlan();
});

// -------- Tabs --------
function setupTabs() {
    const tabButtons = document.querySelectorAll('.tab-button');
    const tabContents = document.querySelectorAll('.tab-content');

    tabButtons.forEach(btn => {
        btn.addEventListener('click', () => {
            const targetId = btn.dataset.tab;

            tabButtons.forEach(b => b.classList.remove('active'));
            btn.classList.add('active');

            tabContents.forEach(c => {
                c.classList.toggle('active', c.id === targetId);
            });

            if (targetId === "tab-weather") {
                loadWeeklyPlan();
            }
        });
    });
}

// -------- MedDispatchRec list --------
let mdrCounter = 1;

function renumberMdrHeadings() {
    const blocks = document.querySelectorAll(".mdr-block");
    let n = 1;
    blocks.forEach(b => {
        const h = b.querySelector("h4");
        if (h) h.textContent = "Medicine Dispatch Record #" + (n++);
    });
}

function addMedDispatchRec() {
    const list = document.getElementById("mdrList");
    const thisIndex = mdrCounter; // for radio button group

    const block = document.createElement("div");
    block.className = "mdr-block";

    block.innerHTML = `
        <h4>Medicine Dispatch Record #${mdrCounter++}</h4>

        <div class="form-row">
            <label>ID</label>
            <input type="number" class="mdr-id">
        </div>

        <div class="form-row">
            <label>Capacity</label>
            <input type="number" class="mdr-capacity">
        </div>
        <div class="form-row">
            <label>Destination Longitude</label>
            <input type="number" placeholder="eg. -3.18625" class="mdr-lng">
        </div>

        <div class="form-row">
            <label>Destination Latitude</label>
            <input type="number" placeholder="eg. 55.94488" class="mdr-lat">
        </div>

        <div class="form-row">
            <label>Temperature</label>
            <div class="temp-group">
                <label><input type="radio" name="temp-${thisIndex}" value="none" checked> None</label>
                <label><input type="radio" name="temp-${thisIndex}" value="cooling"> Cooling</label>
                <label><input type="radio" name="temp-${thisIndex}" value="heating"> Heating</label>
            </div>
        </div>
        <br>
        Optional attributes
        <div class="form-row">
            <label>
                <input type="checkbox" class="mdr-urgent">
                Urgent
            </label>
        </div>
        <div class="form-row">
            <label>
                <input type="checkbox" class="opt-dt">
                Date & time
            </label>
            <div class="opt-dt-field" style="display:none;">
                <input type="datetime-local" class="mdr-opt-datetime">
            </div>
        </div>

        <div class="form-row">
            <label>
                <input type="checkbox" class="opt-maxcost">
                Max cost
            </label>
            <div class="opt-maxcost-field" style="display:none;">
                <input type="number" class="mdr-maxcost" placeholder="Enter max cost">
            </div>
        </div>

        <button type="button" class="btn-secondary remove-mdr">Remove</button>
        <div class="mdr-error"></div>
    `;

    // Remove button
    block.querySelector(".remove-mdr").addEventListener("click", () => {
        block.remove();
        mdrCounter--;
        renumberMdrHeadings();
    });

    setupOptionalTogglesForBlock(block);
    list.appendChild(block);
}

// optional fields for medDispatchRec
function setupOptionalTogglesForBlock(block) {
    const dtCheckbox = block.querySelector('.opt-dt');
    const dtField = block.querySelector('.opt-dt-field');
    if (dtCheckbox && dtField) {
        dtCheckbox.addEventListener('change', () => {
            dtField.style.display = dtCheckbox.checked ? 'block' : 'none';
        });
    }

    const maxCheckbox = block.querySelector('.opt-maxcost');
    const maxField = block.querySelector('.opt-maxcost-field');
    if (maxCheckbox && maxField) {
        maxCheckbox.addEventListener('change', () => {
            maxField.style.display = maxCheckbox.checked ? 'block' : 'none';
        });
    }
}

// ===== Weather UI =====

function formatHour(timeStr) {
    // "2025-11-23T15:00" -> "15:00"
    const parts = timeStr.split("T");
    return parts.length === 2 ? parts[1] : timeStr;
}

function formatDateLabel(dateStr) {
    const d = new Date(dateStr + "T00:00:00");
    const weekdays = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];
    const months = ["Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];

    if (isNaN(d.getTime())) {
        return dateStr;
    }

    const dayName = weekdays[d.getUTCDay()];
    const dayNum = d.getUTCDate();
    const monthName = months[d.getUTCMonth()];

    return `${dayName} ${dayNum} ${monthName}`;
}

function loadWeeklyPlan() {
    fetch("/api/v1/weather/weeklyFlightSlots")
        .then(res => {
            if (!res.ok) throw new Error("HTTP " + res.status);
            return res.json();
        })
        .then(days => {
            const tabsContainer = document.getElementById("weatherTabs");
            const contentsContainer = document.getElementById("weatherTabContents");

            tabsContainer.innerHTML = "";
            contentsContainer.innerHTML = "";

            if (!Array.isArray(days) || days.length === 0) {
                contentsContainer.textContent = "No weather data available.";
                return;
            }

            days.forEach((day, index) => {
                const label = formatDateLabel(day.date);

                const tabBtn = document.createElement("button");
                tabBtn.className = "weather-tab-button";
                if (index === 0) tabBtn.classList.add("active");
                tabBtn.textContent = label;
                tabBtn.dataset.dayIndex = String(index);
                tabsContainer.appendChild(tabBtn);

                const panel = document.createElement("div");
                panel.className = "weather-day-panel";
                if (index === 0) panel.classList.add("active");
                panel.dataset.dayIndex = String(index);

                let html = `
                    <table class="weather-table">
                        <tr>
                            <th>Time</th>
                            <th>Status</th>
                            <th>Temp</th>
                            <th>Wind</th>
                            <th>Rain</th>
                        </tr>
                `;

                day.slots.forEach(slot => {
                    const time = formatHour(slot.time);
                    const temp = Number(slot.temperature);
                    const wind = Number(slot.windSpeed);
                    const rain = Number(slot.precipitation);

                    html += `
                        <tr class="weather-row ${slot.level}">
                            <td>${time}</td>
                            <td>${slot.label}</td>
                            <td>${temp.toFixed(1)}°C</td>
                            <td>${wind.toFixed(1)} km/h</td>
                            <td>${rain.toFixed(2)} mm</td>
                        </tr>
                    `;
                });

                html += `</table>`;
                panel.innerHTML = html;
                contentsContainer.appendChild(panel);
            });

            const dayButtons = tabsContainer.querySelectorAll(".weather-tab-button");
            const dayPanels = contentsContainer.querySelectorAll(".weather-day-panel");

            dayButtons.forEach(btn => {
                btn.addEventListener("click", () => {
                    const idx = btn.dataset.dayIndex;

                    dayButtons.forEach(b => b.classList.remove("active"));
                    btn.classList.add("active");

                    dayPanels.forEach(p => {
                        p.classList.toggle("active", p.dataset.dayIndex === idx);
                    });
                });
            });
        })
        .catch(err => {
            const container = document.getElementById("weatherTabContents");
            container.textContent = "Error loading weekly weather: " + err.message;
            console.error(err);
        });
}

// ===== Validation helpers for MDRs =====

function setBlockError(block, message) {
    const errBox = block.querySelector(".mdr-error");
    if (errBox) {
        errBox.textContent = message || "";
    }
    if (message) {
        block.classList.add("has-error");
    } else {
        block.classList.remove("has-error");
    }
}

function collectAndValidateRequests() {
    const blocks = document.querySelectorAll(".mdr-block");
    const globalError = document.getElementById("mdrListError");

    const requests = [];
    let anyError = false;

    if (globalError) globalError.textContent = "";

    blocks.forEach(block => {
        setBlockError(block, "");  // clear block-level error

        const idVal  = block.querySelector(".mdr-id").value.trim();
        const capVal = block.querySelector(".mdr-capacity").value.trim();
        const lngVal = block.querySelector(".mdr-lng").value.trim();
        const latVal = block.querySelector(".mdr-lat").value.trim();

        const tempRadio = block.querySelector(".temp-group input[type='radio']:checked");
        const temp      = tempRadio ? tempRadio.value : "none";

        const dtCheckbox = block.querySelector(".opt-dt");
        const dtInput    = block.querySelector(".mdr-opt-datetime");

        const maxCheckbox = block.querySelector(".opt-maxcost");
        const maxInput    = block.querySelector(".mdr-maxcost");

        const urgentCheckbox = block.querySelector(".mdr-urgent");
        const isUrgent = !!(urgentCheckbox && urgentCheckbox.checked);

        // if everything is empty, skip this block
        const allEmpty =
            !idVal && !capVal && !lngVal && !latVal &&
            (!dtCheckbox || !dtCheckbox.checked) &&
            (!maxCheckbox || !maxCheckbox.checked);

        if (allEmpty) {
            return;
        }

        const errors = [];

        // basic required fields
        if (!idVal || !capVal || !lngVal || !latVal) {
            errors.push("Please fill ID, capacity, longitude and latitude.");
        }

        const capNum = Number(capVal);
        const lngNum = Number(lngVal);
        const latNum = Number(latVal);

        if (capVal && (isNaN(capNum) || capNum <= 0)) {
            errors.push("Capacity must be a positive number.");
        }
        if ((lngVal && isNaN(lngNum)) || (latVal && isNaN(latNum))) {
            errors.push("Longitude and latitude must be valid numbers.");
        }

        if (lngNum < -180 || lngNum > 180) {
            errors.push("Longitude for delivery is out of range (-180 to 180).")
        }
        if (latNum < -90 || latNum > 90) {
            errors.push("Latitude for delivery is out of range (-90 to 90).")
        }

        let datePart = null;
        let timePart = null;
        if (dtCheckbox && dtCheckbox.checked) {
            if (!dtInput.value) {
                errors.push("Please select a date & time or untick the Date & time option.");
            } else {
                const chosen = new Date(dtInput.value);
                const now = new Date();
                if (chosen < now) {
                    errors.push("Date & time must be in the future.");
                } else {
                    [datePart, timePart] = dtInput.value.split("T");
                }
            }
        }

        if (maxCheckbox && maxCheckbox.checked && maxInput.value.trim() !== "") {
            const maxNum = Number(maxInput.value.trim());
            if (isNaN(maxNum) || maxNum <= 0) {
                errors.push("Max cost must be a positive number.");
            }
        }

        if (errors.length > 0) {
            anyError = true;
            setBlockError(block, errors.join(" "));
            return;
        }

        // ✅ build request object (including urgent flag)
        const req = {
            id: Number(idVal),
            delivery: {
                lng: Number(lngNum),
                lat: Number(latNum)
            },
            requirements: {
                capacity: capNum,
                cooling: temp === "cooling",
                heating: temp === "heating",
                urgent: isUrgent
            },
        };

        if (datePart && timePart) {
            req.date = datePart;
            req.time = timePart;
        }

        if (maxCheckbox && maxCheckbox.checked && maxInput.value.trim() !== "") {
            req.requirements.maxCost = Number(maxInput.value.trim());
        }

        requests.push(req);
    });

    if (anyError) {
        if (globalError) {
            globalError.textContent =
                "Please fix the highlighted delivery records before planning.";
        }
        return null;
    }

    if (requests.length === 0) {
        if (globalError) {
            globalError.textContent =
                "Please enter at least one medicine dispatch record.";
        }
        return null;
    }

    return requests;
}


// ===== calcDeliveryPlan + pretty rendering =====

function runCalcDeliveryPlan() {
    const requests = collectAndValidateRequests();
    if (!requests) {
        return; // validation failed; messages already shown
    }


    fetch("/api/v1/calcDeliveryPlan", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(requests)
    })
        .then(res => {
            if (!res.ok) throw new Error("HTTP " + res.status);
            return res.json();
        })
        .then(renderDeliveryPlan)
        .catch(err => {
            document.getElementById("deliveryPlanOutput").textContent =
                "Error while planning deliveries: " + err.message;
        });
}

function renderDeliveryPlan(plan) {
    const box = document.getElementById("deliveryPlanOutput");

    if (!plan || !Array.isArray(plan.deliveries) || plan.deliveries.length === 0) {
        box.textContent = "No deliveries in the current request.";
        return;
    }

    let html = `
        <div class="delivery-plan-summary">
            <p><strong>Total cost:</strong> £${plan.totalCost.toFixed(2)}</p>
        </div>
    `;

    plan.deliveries.forEach(d => {
        const hasSlot = d.date && d.time;
        const hasDrone = !!d.droneId;

        let cardClass = "failure";
        let pillClass = "failure";
        let icon = "✖";
        let pillText = "Failed";

        if (hasDrone && hasSlot) {
            if (d.weatherLevel === "good") {
                cardClass = "success";
                pillClass = "success";
                icon = "✓";
                pillText = "Planned – good";
            } else if (d.weatherLevel === "caution") {
                cardClass = "caution";
                pillClass = "caution";
                icon = "⚠";
                pillText = "Planned – caution";
            }
        } else if (!hasDrone) {
            pillText = "Failed – no drone";
        } else {
            pillText = "Failed – weather";
        }

        html += `<div class="delivery-card ${cardClass}">`;
        html += `
            <div class="delivery-card-header">
                <h3>${icon} Delivery #${d.deliveryId}</h3>
                <span class="status-pill ${pillClass}">${pillText}</span>
            </div>
        `;

        // aligned fields
        if (hasDrone) {
            html += `
                <p class="field-row">
                    <span class="field-label">Drone:</span>
                    <span class="field-value">${d.droneId}</span>
                </p>
            `;
        } else {
            html += `
                <p class="field-row">
                    <span class="field-label">Drone:</span>
                    <span class="field-value">—</span>
                </p>
            `;
        }

        if (hasSlot) {
            html += `
                <p class="field-row">
                    <span class="field-label">Time slot:</span>
                    <span class="field-value">${d.date} ${d.time}</span>
                </p>
            `;
        }

        if (d.weatherLevel) {
            html += `
                <p class="field-row">
                    <span class="field-label">Weather:</span>
                    <span class="field-value">${d.weatherLevel}</span>
                </p>
            `;
        }

        // message / notes
        html += `
            <p class="field-row">
                <span class="field-label">Notes:</span>
                <span class="field-value">${d.message}</span>
            </p>
        `;

        html += `</div>`;
    });

    box.innerHTML = html;
}
