/*
 * See the NOTICE file distributed with this work for additional
 * information regarding copyright ownership.
 *
 * This is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation; either version 2.1 of
 * the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this software; if not, write to the Free
 * Software Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA
 * 02110-1301 USA, or see the FSF site: http://www.fsf.org.
 */
// Displays the Chart Options parameter of the chart macro editor in the DOM of jsdom (the test files using it run in
// the jsdom environment): the HTML of its editor (projectmanagementcharttypeparams/edit.vm) and the script served to
// the browsers (chartTypeParams.js), with the libraries that XWiki gives it: jQuery and Tom Select (the suggest widget
// of XWiki 18+). The Group By parameter is displayed above, as by property_picker.vm, with its script
// (propertyParameter.js), and the fields that the pickers enhance are hidden from the assistive technologies, as the
// OpenProject macros do (macroEditorLayout.js#hideEnhancedFields). These two scripts are the ones of
// project-management-macro, read from its sources.
import jquery from "jquery";
import TomSelect from "tom-select";
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { loadAmdModule } from "../../../../project-management-macro/src/test/node/amdModule.js";

const RESOURCES = resolve(import.meta.dirname, "../../main/resources");
// The resources of project-management-macro, which the chart editor uses.
const MACRO_RESOURCES = resolve(import.meta.dirname, "../../../../project-management-macro/src/main/resources");

// The suggest widget of XWiki (xwiki-selectize), with its settings that matter here: a Tom Select instance exposed as
// the selectize property of the input, whose list of values is appended to the body.
jquery.fn.xwikiSelectize = function (settings) {
  return this.each((index, input) => {
    input.selectize = new TomSelect(input, {
      labelField: "label",
      searchField: ["value", "label"],
      dropdownParent: "body",
      ...settings,
    });
  });
};

// The HTML of the editor of the parameter, without its Velocity code: the options are displayed in its first element,
// from the template that follows it. Its first element has the client of the macro, set by Velocity.
function getEditorHTML(client) {
  const editor = readFileSync(resolve(RESOURCES,
    "templates/html_displayer/projectmanagementcharttypeparams/edit.vm"), "utf-8");
  return editor.match(/<div class="proj-manag-chart-type-params[\s\S]*<\/template>/)[0]
    .replace("$!escapetool.xml($clientId)", client);
}

// The notifications of XWiki, recording their type, their text and whether they're shown.
function createNotificationClass(notifications) {
  return function (text, type) {
    const notification = { type, text, shown: false };
    notifications.push(notification);
    // The text of the notification is held by a styled element, that the scripts find with Prototype.js.
    const styled = {
      set textContent(value) {
        notification.text = value;
      },
    };
    this.element = { down: () => styled };
    this.show = () => {
      notification.shown = true;
    };
    this.hide = () => {
      notification.shown = false;
    };
    this.replace = (other) => {
      notification.shown = false;
      other.show();
    };
  };
}

/**
 * Displays the Chart Options of the chart macro editor, replacing the content of the page.
 *
 * @param chartOptions the options of each chart type, as returned by the REST resource listing them, e.g. under
 *   "line", or under "line?client=openproject" for the options worded by a client: the request of the options of a
 *   chart type missing from this object fails; the options requested for a macro (e.g. under
 *   "line?client=openproject&macro=openprojectopenclosed") are the ones without the macro when the object doesn't have
 *   them, as the REST resource falls back to the texts without the macro
 * @param chartType the chart type selected in the editor
 * @param value the value of the parameter, e.g. {"metric":"cumulative"}
 * @param client the client of the macro, e.g. openproject, or "" for none
 * @param macroId the data-macroId attribute of the macro editor, e.g. "openprojectopenclosed/xwiki/2.1"
 * @return the notifications displayed by the editor, as {type, text, shown}, the text being the translation key
 */
export function displayChartOptions(chartOptions, chartType = "line", value = "", client = "",
  macroId = "openprojectchart") {
  const typeOptions = Object.keys({ line: true, ...chartOptions }).filter((type) => !type.includes("?"))
    .map((type) => `<option value="${type}">${type}</option>`).join("");
  document.body.innerHTML = `<div class="macro-editor-modal"><div class="macro-editor" data-macroId="${macroId}">
    <div class="macro-parameter"><select name="type">${typeOptions}</select></div>
    <div class="macro-parameter">
      <label for="parameter-property">Group By</label>
      <select id="parameter-property" name="property" class="proj-manag-property-picker"
          aria-labelledby="parameter-property-ts-label">
        <option value="status">Status</option>
        <option value="dueDate">Due Date</option>
      </select>
    </div>
    <div class="macro-parameter">
      ${getEditorHTML(client)}
      <textarea id="proj-manag-chart-type-params" class="hidden"></textarea>
    </div>
  </div></div>`;
  jquery("select[name=type]").val(chartType);
  jquery("#proj-manag-chart-type-params").val(value);
  // The handlers of the editor displayed before.
  jquery(document).off();

  jquery.getJSON = (url) => {
    const request = url.substring(url.lastIndexOf("/") + 1);
    const query = new URLSearchParams(request.split("?")[1] || "");
    query.delete("macro");
    const options = chartOptions[request]
      || chartOptions[request.split("?")[0] + (query.toString() ? "?" + query.toString() : "")];
    return (options ? jquery.Deferred().resolve(options) : jquery.Deferred().reject()).promise();
  };
  const notifications = [];
  const XWiki = {
    contextPath: "/xwiki",
    currentWiki: "xwiki",
    widgets: { Notification: createNotificationClass(notifications) },
  };
  // The modules defined by the scripts, whose factory takes no dependency, then jQuery and the translations.
  const modules = { jquery };
  const define = (name, dependencies, factory) => {
    if (typeof factory === "function") {
      modules[name] = factory();
    }
  };
  const l10n = { get: (key) => key };
  const require = (dependencies, onLoad) => onLoad(...dependencies.map((dependency) =>
    dependency.startsWith("xwiki-l10n!") ? l10n : modules[dependency]));
  loadAmdModule("macro/macroEditorLayout.js").hideEnhancedFields(jquery(".macro-editor"));
  for (const script of [resolve(MACRO_RESOURCES, "js/projectmanagement/macro/propertyParameter.js"),
    resolve(RESOURCES, "js/projectmanagement/macro/chartTypeParams.js")]) {
    new Function("define", "require", "XWiki", readFileSync(script, "utf-8"))(define, require, XWiki);
  }
  return notifications;
}

/**
 * Selects a chart type in the editor displayed by {@link displayChartOptions}, as a user.
 *
 * @param chartType the chart type to select
 */
export function selectChartType(chartType) {
  jquery("select[name=type]").val(chartType).trigger("change");
}
