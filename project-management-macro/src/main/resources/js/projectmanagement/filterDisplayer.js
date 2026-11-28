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
define(['jquery', 'moment', 'moment-jdateformatparser', 'xwiki-selectize'], function ($, moment) {
  /*
   * The date picker is loaded when a date is displayed, from the path given by the filter field: in the macro editor,
   * this script can be loaded before the field is added to the page.
   */
  let loadDatePicker = function () {
    let deps = JSON.parse($('.proj-manag-filter[data-deps], .pm-work-item-source[data-deps]').first()
      .attr('data-deps') || '{}');
    if (deps.daterangepicker) {
      require.config({ paths: { daterangepicker: deps.daterangepicker } });
    }
    return new Promise((resolve, reject) => require(['daterangepicker'], resolve, reject));
  };
  /*
   * The number of seconds that older versions added to the end of a range of dates when saving it, so that the range
   * included its last minute. Without a time picker, this moved the end of the range to 00:00:58 of the next day.
   */
  const RANGE_END_SECONDS = 59;
  /*
   * The dates of a saved value, to select in the date picker: the bounds of an ISO 8601 time interval for the "between"
   * operator, and a single date otherwise, in the ISO 8601 format or the date format of the filter. Empty when there's
   * no saved value or when it can't be parsed, the date picker then selecting the current day.
   */
  let getPickerDates = function (value, operator, dateFormat) {
    let parse = text => {
      // Keep the time zone of the saved date, so that the dates are displayed as they were saved, whatever the time
      // zone of the browser.
      let date = moment.parseZone(text, moment.ISO_8601, true);
      return date.isValid() ? date : moment(text, dateFormat, true);
    };
    if (!value) {
      return {};
    } else if (operator === 'between') {
      let bounds = value.split('/');
      if (bounds.length === 1) {
        // A single date (e.g. saved by an older version) is both the start and the end of the range.
        let date = parse(value);
        return date.isValid() ? { startDate: date, endDate: date.clone() } : {};
      }
      let startDate = parse(bounds[0]);
      let endDate = bounds.length === 2 ? parse(bounds[1]) : moment.invalid();
      if (!startDate.isValid() || !endDate.isValid()) {
        return {};
      }
      // The end of a range is saved at the end of its last minute (hh:mm:59), or, by older versions, 59 seconds after
      // it, which can be on the next day: removing these seconds gives the minute displayed by the date picker.
      if (endDate.seconds() !== 0) {
        endDate.subtract(RANGE_END_SECONDS, 'seconds');
      }
      return { startDate: startDate, endDate: endDate };
    }
    let date = parse(value);
    return date.isValid() ? { startDate: date, endDate: date.clone() } : {};
  };
  /*
   * Gives a text alternative to a field displaying the value of a filter (e.g. "Value for Status"), whose row has no
   * visible label for it, or removes it when there's none.
   */
  let setTextAlternative = function (field, label) {
    if (label) {
      field.attr('aria-label', label);
    } else {
      field.removeAttr('aria-label');
    }
  };
  // The field in which the user types the value of a filter suggesting values, displayed instead of its input.
  let setSuggestTextAlternative = function (inputElem, label) {
    let selectize = inputElem[0].selectize;
    if (selectize) {
      setTextAlternative(selectize.get$('control_input'), label);
    }
  };
  /*
   * A value of a list filter can be written in a query by the text written for it (the queryValue of its suggestion,
   * e.g. the identifier of a project or the name of a status, whatever its case) instead of its id, e.g. by hand: the
   * field then holds that text. The suggestions of such a value take the value that the field holds for it, so that
   * the field has a single option per value: once picked, the value isn't suggested again, and can't be picked twice.
   * The option of its id loaded before, if any and not picked, is removed. A value made of digits is an id, never the
   * text written for another value.
   */
  let useWrittenValues = function (selectize, suggestions) {
    if (!selectize) {
      return suggestions;
    }
    let writtenValues = new Map(Object.keys(selectize.options).filter(value => !/^\d+$/.test(value))
      .map(value => [value.toLowerCase(), value]));
    return suggestions.map(suggestion => {
      let value = suggestion && suggestion.value !== undefined && suggestion.value !== null
        ? String(suggestion.value) : null;
      let queryValue = suggestion && suggestion.queryValue;
      let writtenValue = typeof queryValue === 'string' && writtenValues.get(queryValue.toLowerCase());
      if (value === null || !writtenValue || writtenValue === value || selectize.items.includes(value)) {
        return suggestion;
      }
      if (selectize.options.hasOwnProperty(value)) {
        selectize.removeOption(value);
      }
      return Object.assign({}, suggestion, { value: writtenValue });
    });
  };
  /*
   * The suggestion list of Tom Select (the suggest widget of XWiki 18.x) has the listbox role, so it may only contain
   * options (axe rule aria-required-children), but Tom Select gives no role to the "No results found" message nor to
   * the option adding the typed text: they're made options, the message a disabled one, so that they stay in the list
   * read by screen readers. The message still can't be picked: Tom Select only picks the options it renders as
   * selectable.
   * Selectize (XWiki 15.10) has no such message: its suggestions are left as they are.
   */
  let giveOptionRoles = function (selectize) {
    let render = selectize?.settings?.render;
    if (typeof render?.no_results !== 'function') {
      return;
    }
    let addAttributes = function (templateName, attributes) {
      let renderTemplate = render[templateName];
      if (typeof renderTemplate === 'function') {
        render[templateName] = function (...args) {
          let html = renderTemplate.apply(this, args);
          return html && $(html).attr(attributes)[0];
        };
      }
    };
    addAttributes('no_results', {role: 'option', 'aria-disabled': 'true'});
    addAttributes('option_create', {role: 'option'});
  };

  let clean = function (type, inputElem, operator) {
    let parent = inputElem.parent();
    switch (type) {
      case "boolean":
      case "list":
        if (!inputElem[0]) {
          return;
        }
        if (inputElem[0].selectize) {
          inputElem[0].selectize.destroy();
        } else if (inputElem[0].tomselect) {
          inputElem[0].tomselect.destroy();
        }
        break;
      case "date":
        // A date picker still loading isn't displayed.
        inputElem.removeData('dateDisplay').removeClass('loading');
        parent.find('.proj-manag-date-val').data("daterangepicker")?.remove();
      default:
        parent.children().remove();
        parent.append(inputElem);
    }
  };
  /*
   * Displays the value of a filter: the field holding the value (the given input) or the field displayed instead of
   * it, e.g. a date picker, which is given the text alternative of the value (params.label).
   */
  let display = function (type, inputElem, operator, params) {
    clean(type, inputElem, operator);
    let parent = inputElem.parent();
    inputElem.removeClass('hidden');
    setTextAlternative(inputElem, params.label);
    let builder = $(parent).closest('.proj-manag-constraint-builder')[0];
    window.FilterBuilder.instances.get(builder).element.trigger('displayingFilter', [type, inputElem, operator, params]);
    switch (type) {
      case "number":
        inputElem.attr('type', 'number');
        break;
      case "date":
        if (inputElem.prop('disabled')) {
          inputElem.attr('type', 'text');
          return;
        }
        // The value is marked as loading until the date picker displays it.
        inputElem.attr('type', 'text').addClass('hidden loading');
        let dateDisplay = {};
        inputElem.data('dateDisplay', dateDisplay);
        loadDatePicker().then(() => {
          // The value may have been displayed again, or cleaned, while the date picker was loading.
          if (inputElem.data('dateDisplay') !== dateDisplay) {
            return;
          }
          let dateFormat = params.dateFormat ? moment.toMomentFormatString(params.dateFormat) : 'YYYY/MM/DD HH:mm';
          let dateInput = $('<input />').attr('type', 'text').addClass('proj-manag-date-val');
          setTextAlternative(dateInput, params.label);
          // The date picker selects the saved dates, instead of the current day.
          let pickerDates = getPickerDates(inputElem.val(), operator, dateFormat);
          // Whether the filter had a date when its date picker was opened.
          let hadDate;
          dateInput.on('change', function() {
            let valToSet = '';
            const daterangepicker = $(this).data("daterangepicker");
            if (!daterangepicker) {
              return;
            }
            if (operator === "between") {
              // Serialize the date range as a ISO 8601 time interval, without fractional seconds.
              // See https://en.wikipedia.org/wiki/ISO_8601#Time_intervals
              // The range includes its last minute, i.e. its last day without a time picker (23:59:59).
              let endDate = daterangepicker.endDate.clone().endOf('minute');
              valToSet = `${daterangepicker.startDate.format()}/${endDate.format()}`;
            } else {
              // Use the ISO 8601 representation, without fractional seconds, which the clients can parse (e.g.
              // OpenProject matches the day of the date for its =d operator).
              valToSet = daterangepicker.startDate.format();
            }
            inputElem.val(valToSet);
            inputElem.trigger('change');
          }).appendTo(parent).daterangepicker($.extend({
            // The date picker is displayed in the dialog holding the filter, if any (e.g. the macro editor): added to
            // the end of the page, it would be displayed behind the dialog, which would also take back the focus from
            // its fields (e.g. the time of a date).
            parentEl: inputElem.closest('.modal')[0] || 'body',
            drops: "down",
            opens: "right",
            timePicker: /[Hhkms]/.test(dateFormat),
            singleDatePicker: 'between' != operator,
            timePicker24Hour: true,
            locale: {
              format: dateFormat,
              cancelLabel: "Clear",
            },
          }, pickerDates)).on("hide.daterangepicker", function (e) {
            // Overwrite at instance level the 'hide' function added by Prototype.js to the Element prototype.
            // This removes the 'hide' function only for the event target.
            e.target.hide = undefined;
            // Restore the 'hide' function after the event is handled (i.e. after all the listeners have been called).
            setTimeout(function() {
              // This deletes the local 'hide' key from the instance, making the 'hide' inherited from the prototype
              // visible again (the next calls to 'hide' won't find the key on the instance and thus it will go up
              // the prototype chain).
              delete e.target["hide"];
            }, 0);
          }).on('show.daterangepicker', function () {
            hadDate = inputElem.val() !== '';
          }).on('cancel.daterangepicker', function () {
            // Canceling the date picker of a filter without date doesn't give it the date selected by the date picker.
            if (!hadDate) {
              $(this).val('');
              inputElem.val('').trigger('change');
            }
          });
          // Without saved dates, the field stays empty until a date is picked: the current day, which the date picker
          // selects and displays in the field by default, isn't the value of the filter. Closing the date picker
          // displays the date it selects in the field, and makes it the value of the filter.
          if (!pickerDates.startDate) {
            dateInput.val('');
          }
          // The saved value is now displayed as the date picker formats it (e.g. in the summary of the filters).
          inputElem.removeClass('loading').trigger('dateDisplayed');
        }).catch(error => {
          inputElem.removeClass('loading');
          console.error('Failed to load the date picker.', error);
        });
        break;
      case "list":
        let options = params.options || [];
        let selectizeCfg = {
          create: true,
          // A list filter can match several values (the value of the input holding them separated by commas).
          maxItems: params.multiple ? null : 1,
          // The text searching a value is cleared once a value is picked, so that the next search doesn't start with
          // it. Tom Select (XWiki 18+) keeps it by default, unlike Selectize, which ignores this setting.
          clearAfterSelect: true
        };
        if (options.size() > 0) {
          selectizeCfg.options = options;
        }
        if (params.searchURL) {
          let search = function (text, selectedItem, callback) {
            let searchURL = params.searchURL.replace("{encodedQuery}", encodeURIComponent(text));
            if (selectedItem) {
              let selectedItemParam = 'selectedItem=' + encodeURIComponent(selectedItem);
              searchURL += searchURL.indexOf('?') >= 0 ? '&' + selectedItemParam : '?' + selectedItemParam;
            }
            // The field tells whether the suggestions could be retrieved, so that the source of the values can explain a
            // failure (e.g. the user isn't authenticated to the tool).
            $.getJSON(searchURL)
              .then(function (results) {
                inputElem.trigger('suggestionsLoaded');
                if (Array.isArray(results)) {
                  callback(useWrittenValues(inputElem[0] && inputElem[0].selectize, results));
                  return;
                }
                callback([]);
            })
            .catch(function (e) {
              console.log(`error trying to retrieve selectize searchUrl ${searchURL} elements.` + e);
              inputElem.trigger('suggestionsFailed', [e && e.status]);
              callback([]);
            });
          };
          selectizeCfg.load = function (text, callback) {
            search(text, params.multiple ? '' : inputElem.val(), callback);
          };
          // Each selected value is loaded on its own, to get its label.
          selectizeCfg.loadSelected = function (value, callback) {
            search('', value, callback);
          };
          // The suggestions are filtered again on the text typed, by the field: on the text written for them in a query
          // too (e.g. the identifier of a project), by which the tool can find them, so that it doesn't drop them.
          selectizeCfg.searchField = ['value', 'label', 'hint', 'queryValue'];
        }
        inputElem.xwikiSelectize(selectizeCfg);
        giveOptionRoles(inputElem[0].selectize);
        setSuggestTextAlternative(inputElem, params.label);
        break;
      case "boolean":
        inputElem.attr('type', 'text');
        inputElem.xwikiSelectize({
          create: false,
          options: [
            {
              value: params.trueValue || 'true',
              label: params.trueValue || 'true'
            },
            {
              value: params.falseValue || 'false',
              label: params.falseValue || 'false'
            }
          ],
          maxItems: 1
        });
        giveOptionRoles(inputElem[0].selectize);
        setSuggestTextAlternative(inputElem, params.label);
        break;
      default: // text
        inputElem.attr('type', 'text');
        break;
    }
  };
  return {
    display: display,
    clean: clean
  };
});
