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
/**
 * The editor of the Types parameter of the OpenProject calendar macro: a checkbox per type, backed by the hidden input
 * holding the value of the parameter, e.g. WORK_PACKAGE,SPRINT. The types equal to the default value of the parameter
 * are written as an empty value, which the macro editor doesn't write: it can't compare the default value of a list
 * parameter (a JSON array) with the value of an input.
 */
define('openproject-calendar-types', [], function() {
  'use strict';

  /**
   * @param value a list of types separated by commas, e.g. WORK_PACKAGE,SPRINT
   * @return the types, e.g. ['WORK_PACKAGE', 'SPRINT']
   */
  const split = function(value) {
    return (value || '').split(',').map(type => type.trim()).filter(type => type !== '');
  };

  /**
   * @param value the value of the hidden input
   * @param defaultValue the default value of the parameter, e.g. WORK_PACKAGE
   * @return the types to check, the default ones when the input holds no value
   */
  const toCheckedTypes = function(value, defaultValue) {
    return split(value === '' ? defaultValue : value);
  };

  /**
   * @param types the checked types, e.g. ['WORK_PACKAGE', 'SPRINT']
   * @param defaultValue the default value of the parameter, e.g. WORK_PACKAGE
   * @return the value of the parameter, e.g. WORK_PACKAGE,SPRINT: an empty string (no parameter written) for the
   *     default types, and a space (an empty list) for no type
   */
  const toParameter = function(types, defaultValue) {
    const defaultTypes = split(defaultValue);
    if (types.length === defaultTypes.length && types.every(type => defaultTypes.includes(type))) {
      return '';
    }
    return types.length > 0 ? types.join(',') : ' ';
  };

  // Maps a type (e.g. SPRINT) to the id of the parameter holding its color (e.g. sprintColor).
  const toColorParameterId = function(type) {
    return type.toLowerCase().replace(/_([a-z])/g, (match, letter) => letter.toUpperCase()) + 'Color';
  };

  // Displays the color of a type only when the type is checked.
  const toggleColor = function(checkbox) {
    const colorParameter =
      document.querySelector('li.macro-parameter[data-id="' + toColorParameterId(checkbox.value) + '"]');
    if (colorParameter) {
      colorParameter.style.display = checkbox.checked ? '' : 'none';
    }
  };

  // The fields already bound to their hidden input.
  const boundFields = new WeakSet();

  return {
    toCheckedTypes,
    toParameter,

    /**
     * Check the types held by the hidden input, and write the checked types back into it when they change.
     *
     * @param field the element holding the hidden input and the checkboxes
     */
    bind: function(field) {
      const hiddenInput = field.querySelector('.openproject-calendar-types');
      if (!hiddenInput || boundFields.has(field)) {
        return;
      }
      boundFields.add(field);
      const checkboxes = Array.from(field.querySelectorAll('.openproject-calendar-type'));
      const defaultValue = hiddenInput.dataset.defaultValue;
      const checkedTypes = toCheckedTypes(hiddenInput.value, defaultValue);
      checkboxes.forEach(checkbox => {
        checkbox.checked = checkedTypes.includes(checkbox.value);
        toggleColor(checkbox);
      });
      const getCheckedTypes = () => checkboxes.filter(checkbox => checkbox.checked).map(checkbox => checkbox.value);
      // The macro editor fills the hidden input with the default value when the parameter isn't set: keep the
      // parameter unset. The other values are kept as they are until a type changes.
      if (toParameter(getCheckedTypes(), defaultValue) === '') {
        hiddenInput.value = '';
      }
      checkboxes.forEach(checkbox => checkbox.addEventListener('change', () => {
        hiddenInput.value = toParameter(getCheckedTypes(), defaultValue);
        toggleColor(checkbox);
      }));
    }
  };
});

require(['jquery', 'openproject-calendar-types'], function($, calendarTypes) {
  'use strict';

  // The macro editor sets the value of the hidden input before adding the field to the page. This script is loaded by
  // the first macro editor displaying the field, possibly after the editor is displayed.
  const bindFields = function(elements) {
    $(elements).find('.openproject-calendar-types').addBack('.openproject-calendar-types').each(function() {
      calendarTypes.bind(this.parentElement);
    });
  };
  $(document).on('xwiki:dom:updated', function(event, data) {
    bindFields(data && data.elements);
  });
  bindFields(document.body);
});
