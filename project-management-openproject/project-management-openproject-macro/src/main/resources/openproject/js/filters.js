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
 require.config({
   paths: {
     'openproject-connection': new XWiki.Document(XWiki.Model.resolve('Main.WebHome', XWiki.EntityType.DOCUMENT))
       .getURL('jsx', 'resource=openproject/js/connection.js'),
     'openproject-version-suggestions': new XWiki.Document(XWiki.Model.resolve('Main.WebHome',
       XWiki.EntityType.DOCUMENT)).getURL('jsx', 'resource=openproject/js/versionSuggestions.js'),
     'openproject-not-authorized-message': new XWiki.Document(XWiki.Model.resolve('Main.WebHome',
       XWiki.EntityType.DOCUMENT)).getURL('jsx', 'resource=openproject/js/notAuthorizedMessage.js')
   }
 });
 define('openproject.filters.messages', {
   prefix: 'openproject.macro.source.list.',
   keys: ['retrievalFailed']
 });
 require(['jquery', 'openproject-connection', 'openproject-version-suggestions', 'openproject-not-authorized-message'],
   function ($, connection, versionSuggestions, notAuthorizedMessage) {
   let getInstance = connection.getInstance;
   // The work items picked in the macro editor are searched on the connection used by the macro.
   $(document).on('pm:collectSourceParameters', '.macro-editor-modal .pm-work-item-source', function (event, params) {
     let instance = getInstance();
     if (instance) {
       params.instance = instance;
     }
   });
   /*
    * The widget of the source parameter waits for this script, which can load after its own one, before resolving the
    * picked work items: it's told that the connection can now be collected (see workItemSourceParameter.js).
    */
   let sourceParametersReady = function (widgets) {
     widgets.filter('[data-source-parameters="pending"]').attr('data-source-parameters', 'ready')
       .trigger('pm:sourceParametersChanged');
   };
   sourceParametersReady($('.macro-editor-modal .pm-work-item-source'));
   $(document).on('xwiki:dom:updated', function (event, data) {
     sourceParametersReady($((data && data.elements) || []).find('.pm-work-item-source'));
   });
   // Without a connection, the values of the filters can't be suggested: the user is told to choose one.
   let updateNoConnectionHint = function () {
     $('.macro-editor-modal .op-filters-no-connection').toggleClass('hidden', getInstance() !== '');
   };
   /*
    * The properties of the chosen instance, e.g. its custom fields, can be filtered on, and the values of the filters
    * are suggested from it. Without an instance, the generic properties are loaded. When the user changes the
    * connection, the filters already added are displayed again, so that they suggest the values of the new instance
    * instead of the ones of the instance chosen before.
    */
   let loadInstanceProperties = function (builderElement, connectionChanged) {
     let instance = getInstance();
     let builder = window.FilterBuilder && window.FilterBuilder.instances.get(builderElement[0]);
     // The builder starts with the generic properties, the ones loaded without an instance.
     if (builder && builder.setSourceParameters && (builderElement.data('instance') || '') !== instance) {
       builderElement.data('instance', instance);
       builder.setSourceParameters(instance ? {instance: instance} : {}, connectionChanged);
     }
   };
   /*
    * The versions suggested for a filter are the ones available in the projects that the builder filters on ("is"),
    * if any. The projects are read each time the suggestions are requested, since the filter on the projects can
    * change after the filter on the versions is displayed.
    */
   let restrictVersionsToFilteredProjects = function (builderElement, params) {
     let descriptor = Object.getOwnPropertyDescriptor(params, 'searchURL');
     if (!descriptor || descriptor.get || !versionSuggestions.isVersionSearch(params.searchURL)) {
       return;
     }
     let searchURL = params.searchURL;
     Object.defineProperty(params, 'searchURL', {
       configurable: true,
       enumerable: true,
       get: function () {
         let builder = window.FilterBuilder && window.FilterBuilder.instances.get(builderElement);
         return versionSuggestions.getSearchURL(searchURL, builder && builder.getConstraints().project);
       }
     });
   };
   /*
    * When the values of a filter can't be suggested because the current user can't read the data of the connection,
    * the message of the macros is displayed above the filters. Its link to connect the OpenProject account opens in a
    * new tab, so that the edited macro isn't lost, and comes back to the edited page.
    */
   let notAuthorizedMessages = notAuthorizedMessage.createMessageLoader(function (instance) {
     let pluginReference = XWiki.Model.resolve('OpenProject.Code.CKEditorPlugin', XWiki.EntityType.DOCUMENT,
       XWiki.currentDocument.documentReference);
     let url = new XWiki.Document(pluginReference).getURL('get',
       $.param({outputSyntax: 'plain', connection: instance}));
     return Promise.resolve($.getJSON(url)).then(response => response && response.notAuthorizedMessage);
   });
   let createNotAuthorizedMessage = function (message, className) {
     let container = $('<div></div>').addClass(className).html(message);
     container.find('a[href]').each(function () {
       $(this).attr({
         href: notAuthorizedMessage.getLinkURL(this.href, window.location.href,
           XWiki.currentDocument.getURL('view')),
         target: '_blank',
         rel: 'noopener'
       });
     });
     return container;
   };
   let notAuthorizedNotifier = notAuthorizedMessage.createNotifier({
     getConnection: getInstance,
     getMessage: notAuthorizedMessages.get,
     forgetMessage: notAuthorizedMessages.forget,
     show: function (message, builderElement) {
       if ($('.macro-editor-modal .op-filters-not-authorized').length) {
         return;
       }
       builderElement.before(createNotAuthorizedMessage(message, 'op-filters-not-authorized'));
     },
     remove: function () {
       $('.macro-editor-modal .op-filters-not-authorized').remove();
     }
   });
   /*
    * The same message is displayed above the picker of the specific work packages when it can't search or look up
    * the work packages (see workItemPicker.js), which then can't be found. When the user can read the data of the
    * connection, the request failed for another reason (e.g. OpenProject can't be reached): a generic error message is
    * displayed instead, as the work package search of the WYSIWYG editor does. Each message replaces the other one.
    */
   let showPickerMessage = function (picker, className, createMessage) {
     if (!picker.children('.' + className).length) {
       picker.children('.op-picker-not-authorized, .op-picker-failed').remove();
       picker.prepend(createMessage());
     }
   };
   let pickerNotAuthorizedNotifier = notAuthorizedMessage.createNotifier({
     getConnection: getInstance,
     getMessage: notAuthorizedMessages.get,
     forgetMessage: notAuthorizedMessages.forget,
     show: function (message, picker) {
       showPickerMessage(picker, 'op-picker-not-authorized',
         () => createNotAuthorizedMessage(message, 'op-picker-not-authorized'));
     },
     showFailure: function (picker) {
       // The translation is loaded once needed, so that the other features of this script don't depend on it.
       require(['xwiki-l10n!openproject.filters.messages'], function (l10n) {
         showPickerMessage(picker, 'op-picker-failed', () => $('<div class="box errormessage op-picker-failed"></div>')
           .attr('role', 'alert').text(l10n.get('retrievalFailed')));
       });
     },
     remove: function () {
       $('.macro-editor-modal').find('.op-picker-not-authorized, .op-picker-failed').remove();
     }
   });
   $(document).on('suggestionsFailed', '.macro-editor-modal .pm-workitem-picker', function () {
     pickerNotAuthorizedNotifier.suggestionsFailed($(this));
   });
   $(document).on('suggestionsLoaded', '.macro-editor-modal .pm-workitem-picker',
     pickerNotAuthorizedNotifier.suggestionsLoaded);
   let init = function (event, builderElement) {
     let element = builderElement || (window.FilterBuilder && window.FilterBuilder.instances.size > 0
       && window.FilterBuilder.instances.values().next().value.element);
     if (element) {
       element.on('displayingFilter', function (e, a, b, c, d) {
         if (d.searchURL && d.searchURL.includes('{instance}')) {
           let instance = getInstance();
           if (instance) {
             d.searchURL = d.searchURL.replace('{instance}', encodeURIComponent(instance));
           } else {
             // The suggestions can't be requested without an instance: only the typed values are proposed.
             delete d.searchURL;
           }
         }
         restrictVersionsToFilteredProjects(e.currentTarget, d);
       });
       element.off('suggestionsFailed.openproject').on('suggestionsFailed.openproject', function () {
         notAuthorizedNotifier.suggestionsFailed(element);
       });
       // The message goes away once the suggestions work, e.g. after the user connected their account in another tab.
       element.off('suggestionsLoaded.openproject').on('suggestionsLoaded.openproject',
         notAuthorizedNotifier.suggestionsLoaded);
       // The builder is registered right after it's initialized.
       setTimeout(() => {
         loadInstanceProperties(element, false);
         updateNoConnectionHint();
       }, 0);
     }
   };
   init();
   $(document).on('filterBuilderInitialized', init);
   $(document).on('change', '.macro-editor-modal :input[name="instance"]', function () {
     updateNoConnectionHint();
     // The picked work items are shown as found on the chosen connection.
     $(this).closest('.macro-editor-modal').find('.pm-work-item-source').trigger('pm:sourceParametersChanged');
     notAuthorizedNotifier.connectionChanged();
     pickerNotAuthorizedNotifier.connectionChanged();
     if (window.FilterBuilder) {
       window.FilterBuilder.instances.forEach(builder => loadInstanceProperties(builder.element, true));
     }
   });
 });
