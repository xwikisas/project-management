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
// @vitest-environment jsdom
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { beforeEach, describe, expect, it } from "vitest";

const SOURCE = resolve(import.meta.dirname, "../../../main/resources/openproject/js/calendarTypes.js");

/**
 * @return the module defined by the script served to the browsers, without running the code that needs a page
 */
function loadModule() {
  let module;
  const define = (name, dependencies, factory) => {
    module = factory();
  };
  const require = () => {};
  new Function("define", "require", readFileSync(SOURCE, "utf-8"))(define, require);
  return module;
}

const calendarTypes = loadModule();

describe("calendarTypes", () => {
  describe("toParameter", () => {
    it.each([
      // The default types: the macro editor writes no parameter.
      [["WORK_PACKAGE"], "WORK_PACKAGE", ""],
      [["SPRINT", "WORK_PACKAGE"], "WORK_PACKAGE,SPRINT", ""],
      [["WORK_PACKAGE", "SPRINT"], "WORK_PACKAGE", "WORK_PACKAGE,SPRINT"],
      [["SPRINT"], "WORK_PACKAGE", "SPRINT"],
      // No type: an empty list, which the macro editor writes.
      [[], "WORK_PACKAGE", " "],
      [["WORK_PACKAGE"], "", "WORK_PACKAGE"],
    ])("%j with the default %s", (types, defaultValue, expected) => {
      expect(calendarTypes.toParameter(types, defaultValue)).toBe(expected);
    });
  });

  describe("bind", () => {
    let field;
    let hiddenInput;

    // The field displayed by the macro editor, which sets the value of the parameter (or its default value) in the
    // hidden input before the script binds it.
    const display = (value) => {
      document.body.innerHTML = `
        <ul>
          <li class="macro-parameter" data-id="types">
            <div class="macro-parameter-field">
              <input type="hidden" name="types" data-default-value="WORK_PACKAGE"
                class="openproject-calendar-types"/>
              <div class="openproject-calendar-types-checkboxes">
                <label><input type="checkbox" class="openproject-calendar-type" value="WORK_PACKAGE"/></label>
                <label><input type="checkbox" class="openproject-calendar-type" value="SPRINT"/></label>
                <label><input type="checkbox" class="openproject-calendar-type" value="VERSION"/></label>
              </div>
            </div>
          </li>
          <li class="macro-parameter" data-id="sprintColor"></li>
          <li class="macro-parameter" data-id="versionColor"></li>
        </ul>`;
      field = document.querySelector(".macro-parameter-field");
      hiddenInput = field.querySelector(".openproject-calendar-types");
      hiddenInput.value = value;
      calendarTypes.bind(field);
    };

    const checkbox = (type) => field.querySelector(`.openproject-calendar-type[value="${type}"]`);

    const checkedTypes = () => Array.from(field.querySelectorAll(".openproject-calendar-type:checked"))
      .map(input => input.value);

    const isColorDisplayed = (id) => document.querySelector(`li[data-id="${id}"]`).style.display !== "none";

    const change = (type, checked) => {
      checkbox(type).checked = checked;
      checkbox(type).dispatchEvent(new Event("change"));
    };

    beforeEach(() => {
      document.body.innerHTML = "";
    });

    it("writes no parameter for the untouched default types", () => {
      // A new calendar: the macro editor sets the default value.
      display("WORK_PACKAGE");

      expect(checkedTypes()).toEqual(["WORK_PACKAGE"]);
      expect(isColorDisplayed("sprintColor")).toBe(false);
      // The macro editor writes no parameter.
      expect(hiddenInput.value).toBe("");
    });

    it("writes the changed types", () => {
      display("WORK_PACKAGE");

      change("SPRINT", true);

      expect(hiddenInput.value).toBe("WORK_PACKAGE,SPRINT");
      expect(isColorDisplayed("sprintColor")).toBe(true);

      change("SPRINT", false);

      // Back to the default types.
      expect(hiddenInput.value).toBe("");

      change("WORK_PACKAGE", false);

      expect(hiddenInput.value).toBe(" ");
    });

    it("keeps the types of the macro", () => {
      display("SPRINT,VERSION");

      expect(checkedTypes()).toEqual(["SPRINT", "VERSION"]);
      expect(isColorDisplayed("sprintColor")).toBe(true);
      expect(isColorDisplayed("versionColor")).toBe(true);
      expect(hiddenInput.value).toBe("SPRINT,VERSION");
    });

    it("checks no type for an empty list", () => {
      display(" ");

      expect(checkedTypes()).toEqual([]);
      expect(hiddenInput.value).toBe(" ");
    });

    it("binds a field once", () => {
      display("WORK_PACKAGE");
      change("VERSION", true);

      calendarTypes.bind(field);

      expect(checkedTypes()).toEqual(["WORK_PACKAGE", "VERSION"]);
      expect(hiddenInput.value).toBe("WORK_PACKAGE,VERSION");
    });
  });
});
