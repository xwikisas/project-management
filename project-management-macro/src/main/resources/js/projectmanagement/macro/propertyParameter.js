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
 * Keeps a picker whose value is held by a hidden input (the picker itself having no name, see
 * openprojectprojectdetailsproperty/edit.vm) in sync with that input, which the macro editor fills with the value of
 * the parameter, or with its default value. When the input has a default value (its data-default-value attribute), the
 * values equal to it are written as an empty value, which the macro editor doesn't write: it can't compare the default
 * value of a list parameter (a JSON array) with the value of an input.
 * This works around the macro editor of XWiki versions older than 17.10 (see edit.vm): remove it when the minimal
 * supported XWiki version is 17.10 or later.
 */
define('projectmanagement-property-parameter', [], function () {
  'use strict';

  /**
   * @param value a list of values separated by commas, e.g. NAME,STATUS
   * @return the values, e.g. ['NAME', 'STATUS']
   */
  let split = function (value) {
    return (value || '').split(',').map(item => item.trim()).filter(item => item !== '');
  };

  /**
   * @param values the selected values, e.g. ['NAME', 'STATUS']
   * @param defaultValue the default value of the parameter, e.g. NAME,DESCRIPTION,STATUS, undefined when it has none
   * @return the value of the parameter, e.g. NAME,STATUS: when the parameter has a default value, an empty string (no
   *     parameter written) for the default values, in any order, and a space (an empty list) for no value
   */
  let toParameter = function (values, defaultValue) {
    if (defaultValue === undefined) {
      return values.join(',');
    }
    // Compared as sets: a value written twice (e.g. NAME,name,STATUS) doesn't stand for another default value.
    let uniqueValues = new Set(values);
    let defaultValues = new Set(split(defaultValue));
    if (uniqueValues.size === defaultValues.size && [...uniqueValues].every(value => defaultValues.has(value))) {
      return '';
    }
    return values.length > 0 ? values.join(',') : ' ';
  };

  /**
   * Select the values held by the hidden input of the picker, and write the selected values back into it when they
   * change.
   *
   * @param picker the select element of the picker, as a jQuery object
   */
  let syncWithValueInput = function (picker) {
    let valueInput = picker.closest('.proj-manag-property-picker-field').find('input.proj-manag-property-picker-value');
    if (valueInput.length === 0) {
      return;
    }
    let defaultValue = valueInput.attr('data-default-value');
    let value = valueInput.val() || '';
    // Like the macro editor does for the select inputs: use the value of the option matching each value regardless of
    // the case (the parameter values are case insensitive), and add an option for the values matching none, so that
    // they are kept.
    let values = split(value === '' && defaultValue !== undefined ? defaultValue : value).map(item => {
      let option = picker.find('option').filter(function () {
        return this.value.toUpperCase() === item.toUpperCase();
      });
      if (option.length > 0) {
        return option.first().val();
      }
      let newOption = document.createElement('option');
      newOption.value = item;
      newOption.textContent = item;
      picker.append(newOption);
      return item;
    });
    picker.val(values);
    // The macro editor fills the hidden input with the default value when the parameter isn't set: keep the parameter
    // unset. The other values are kept as they are until the selection changes.
    if (defaultValue !== undefined && toParameter(values, defaultValue) === '') {
      valueInput.val('');
    }
    picker.off('change.valueInput').on('change.valueInput', function () {
      let selected = picker.val() || [];
      valueInput.val(toParameter(Array.isArray(selected) ? selected : [selected], defaultValue));
    });
  };

  return {
    toParameter,
    syncWithValueInput
  };
});

require(['jquery', 'projectmanagement-property-parameter'], function ($, propertyParameter) {
  let syncWithValueInput = propertyParameter.syncWithValueInput;

  let selectizeWithCustomizations = function () {

    // The remove_button plugin fails at the following lines 
    // https://github.com/selectize/selectize.js/blob/c635f80a35d0b02cc48982ac7ace630fb5bde9bf/src/plugins/remove_button/plugin.js#L49-L50
    // because the html_container is passed as a jquery object, due to the xwiki customizations, while the plugin expects a string.
    // As a patch, we define the used and use them over the element html.
    $.fn.search = function (substr) {
      return this.prop('outerHTML').search(substr);
    };
    $.fn.substring = function (startIndex, endIndex) {
      return this.prop('outerHTML').substring(startIndex, endIndex);
    };

    let options = {
      plugins: {
        remove_button: {
          title: $('.proj-manag-property-picker').data('remove-title') || 'Remove',
          className: 'proj-manag-property-remove'
        }
      }
    };
    let element = $('.proj-manag-property-picker');
    if (!element.attr('multiple')) {
      delete options.plugins;
    }
    element.not('.selectized').each(function () {
      syncWithValueInput($(this));
    });
    element.xwikiSelectize(options);
    //delete $.fn.search;
    //delete $.fn.substring;
  };
  $(document).on('show.bs.modal', '.modal', function () {
    let modal = $(this);
    setTimeout(() => {
      const content = $(this).find('.macro-editor'); // adjust selector
      if (!content || content.length <= 0) {
        console.log('Modal content not found');
        return;
      }
      if (!content[0].classList.contains('loading')) {
        selectizeWithCustomizations();
        return;
      }
      const observer = new MutationObserver(() => {
        if (!content[0].classList.contains('loading')) {
          observer.disconnect();
          selectizeWithCustomizations();
        }
      });

      observer.observe(content[0], {
        attributes: true,
        attributeFilter: ['class'],
        subtree: true
      });
    });

  });
  $(document).on('hide.bs.modal', '.modal', function () {
    delete $.fn.search;
    delete $.fn.substring;
  });
  selectizeWithCustomizations();
});
