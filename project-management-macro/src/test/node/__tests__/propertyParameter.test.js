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
// The picker of a property parameter whose value is held by a hidden input, like the Properties field of the
// OpenProject Project Details macro (openprojectprojectdetailsproperty/edit.vm).
import jquery from "jquery";
import { beforeEach, describe, expect, it } from "vitest";
import { loadAmdModule } from "../amdModule.js";

const propertyParameter = loadAmdModule("macro/propertyParameter.js");

describe("propertyParameter", () => {
  describe("toParameter", () => {
    it.each([
      // The default values, in any order: the macro editor writes no parameter.
      [["NAME", "DESCRIPTION", "STATUS"], "NAME,DESCRIPTION,STATUS", ""],
      [["STATUS", "NAME", "DESCRIPTION"], "NAME,DESCRIPTION,STATUS", ""],
      [["NAME", "STATUS"], "NAME,DESCRIPTION,STATUS", "NAME,STATUS"],
      [["NAME", "DESCRIPTION", "STATUS", "ID"], "NAME,DESCRIPTION,STATUS", "NAME,DESCRIPTION,STATUS,ID"],
      // Compared as sets: a value written twice doesn't stand for another default value.
      [["NAME", "NAME", "STATUS"], "NAME,DESCRIPTION,STATUS", "NAME,NAME,STATUS"],
      [["NAME", "DESCRIPTION", "STATUS", "NAME"], "NAME,DESCRIPTION,STATUS", ""],
      // No value: an empty list, which the macro editor writes.
      [[], "NAME,DESCRIPTION,STATUS", " "],
      // No default value.
      [["NAME", "STATUS"], undefined, "NAME,STATUS"],
      [[], undefined, ""],
    ])("%j with the default %s", (values, defaultValue, expected) => {
      expect(propertyParameter.toParameter(values, defaultValue)).toBe(expected);
    });
  });

  describe("syncWithValueInput", () => {
    let picker;
    let valueInput;

    // The field displayed by the macro editor, which sets the value of the parameter (or its default value) in the
    // hidden input before the script syncs the picker with it.
    const display = (value, defaultValue = "NAME,DESCRIPTION,STATUS") => {
      const defaultAttribute = defaultValue === null ? "" : `data-default-value="${defaultValue}"`;
      document.body.innerHTML = `
        <div class="proj-manag-property-picker-field">
          <input type="hidden" name="properties" class="proj-manag-property-picker-value" ${defaultAttribute}/>
          <select class="proj-manag-property-picker" multiple>
            ${["ID", "NAME", "IDENTIFIER", "DESCRIPTION", "STATUS", "CREATED"]
              .map((property) => `<option value="${property}">${property}</option>`).join("")}
          </select>
        </div>`;
      valueInput = jquery("input.proj-manag-property-picker-value");
      valueInput.val(value);
      picker = jquery("select.proj-manag-property-picker");
      propertyParameter.syncWithValueInput(picker);
    };

    // Selects the given values, as the picker does.
    const select = (...values) => {
      picker.val(values).trigger("change");
    };

    beforeEach(() => {
      document.body.innerHTML = "";
    });

    it("writes no parameter for the untouched default properties", () => {
      // A new macro: the macro editor sets the default value.
      display("NAME,DESCRIPTION,STATUS");

      expect(picker.val()).toEqual(["NAME", "DESCRIPTION", "STATUS"]);
      // The macro editor writes no parameter.
      expect(valueInput.val()).toBe("");
    });

    it("writes the changed properties", () => {
      display("NAME,DESCRIPTION,STATUS");

      select("NAME", "STATUS");

      expect(valueInput.val()).toBe("NAME,STATUS");

      // Back to the default properties, selected in another order.
      select("STATUS", "NAME", "DESCRIPTION");

      expect(valueInput.val()).toBe("");

      // All the properties removed: an empty list.
      select();

      expect(valueInput.val()).toBe(" ");
    });

    it("keeps the properties of the macro", () => {
      display("id,STATUS");

      expect(picker.val()).toEqual(["ID", "STATUS"]);
      expect(valueInput.val()).toBe("id,STATUS");
    });

    it("writes no parameter for the default properties written in another case", () => {
      display("name,description,status");

      expect(picker.val()).toEqual(["NAME", "DESCRIPTION", "STATUS"]);
      expect(valueInput.val()).toBe("");
    });

    it("keeps the properties of the macro holding a property twice", () => {
      display("NAME,name,STATUS");

      expect(picker.val()).toEqual(["NAME", "STATUS"]);
      expect(valueInput.val()).toBe("NAME,name,STATUS");
    });

    it("writes the selected values of a picker with an empty default value", () => {
      display("NAME", "");

      expect(picker.val()).toEqual(["NAME"]);
      expect(valueInput.val()).toBe("NAME");

      // No property: the default value.
      select();

      expect(valueInput.val()).toBe("");
    });

    it("selects the default properties when the input is empty", () => {
      display("");

      expect(picker.val()).toEqual(["NAME", "DESCRIPTION", "STATUS"]);
      expect(valueInput.val()).toBe("");
    });

    it("selects no property for an empty list", () => {
      display(" ");

      expect(picker.val()).toEqual([]);
      expect(valueInput.val()).toBe(" ");
    });

    it("keeps the values matching no property", () => {
      display("NAME,UNKNOWN");

      expect(picker.val()).toEqual(["NAME", "UNKNOWN"]);
      expect(valueInput.val()).toBe("NAME,UNKNOWN");
    });

    it("writes the selected values of a picker without default value", () => {
      display("NAME,DESCRIPTION,STATUS", null);

      expect(valueInput.val()).toBe("NAME,DESCRIPTION,STATUS");

      select();

      expect(valueInput.val()).toBe("");
    });
  });
});
