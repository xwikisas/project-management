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
package com.xwiki.projectmanagement.openproject.internal.listener;

import java.io.StringReader;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xwiki.bridge.event.DocumentCreatedEvent;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.LocalDocumentReference;
import org.xwiki.observation.EventListener;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.internal.parser.DefaultContentParser;
import org.xwiki.rendering.internal.parser.reference.type.URLResourceReferenceTypeParser;
import org.xwiki.rendering.internal.renderer.plain.PlainTextRenderer;
import org.xwiki.rendering.internal.renderer.plain.PlainTextRendererFactory;
import org.xwiki.rendering.internal.syntax.DefaultSyntaxRegistry;
import org.xwiki.rendering.macro.Macro;
import org.xwiki.rendering.macro.MacroContentParser;
import org.xwiki.rendering.macro.MacroId;
import org.xwiki.rendering.macro.MacroLookupException;
import org.xwiki.rendering.macro.MacroManager;
import org.xwiki.rendering.macro.descriptor.DefaultContentDescriptor;
import org.xwiki.rendering.macro.descriptor.MacroDescriptor;
import org.xwiki.rendering.parser.Parser;
import org.xwiki.rendering.renderer.reference.link.LinkLabelGenerator;
import org.xwiki.rendering.syntax.Syntax;
import org.xwiki.test.annotation.ComponentList;
import org.xwiki.test.junit5.mockito.InjectComponentManager;
import org.xwiki.test.junit5.mockito.MockComponent;
import org.xwiki.test.mockito.MockitoComponentManager;
import org.xwiki.test.page.XWikiSyntax21ComponentList;

import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.objects.BaseObject;
import com.xpn.xwiki.test.MockitoOldcore;
import com.xpn.xwiki.test.junit5.mockito.InjectMockitoOldcore;
import com.xpn.xwiki.test.junit5.mockito.OldcoreTest;
import com.xpn.xwiki.test.reference.ReferenceComponentList;
import com.xwiki.commons.internal.document.DefaultMacroUtils;
import com.xwiki.commons.internal.document.IterativeMacroBlockFinder;
import com.xwiki.projectmanagement.internal.source.QueryWorkItemSource;
import com.xwiki.projectmanagement.internal.source.WorkItemSourceReader;
import com.xwiki.projectmanagement.relations.RelationsManager;
import com.xwiki.projectmanagement.relations.store.ProjectManagementRelation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link OpenProjectSpaceCreatingListener}, with the real parser and renderer of the page content.
 *
 * @version $Id$
 */
@OldcoreTest
@XWikiSyntax21ComponentList
@ReferenceComponentList
@ComponentList({ IterativeMacroBlockFinder.class, DefaultMacroUtils.class, OpenProjectSpaceCreatingListener.class,
    ProjectMacroRestrictor.class, MissingFeatureMacroRemover.class, URLResourceReferenceTypeParser.class,
    PlainTextRendererFactory.class, PlainTextRenderer.class, DefaultSyntaxRegistry.class, DefaultContentParser.class, QueryWorkItemSource.class, WorkItemSourceReader.class })
class OpenProjectSpaceCreatingListenerTest
{
    private static final LocalDocumentReference SPACE_MARKER_CLASS =
        new LocalDocumentReference(List.of("OpenProject", "Code"), "SpacePageMarkerClass");

    private static final DocumentReference PAGE = new DocumentReference("xwiki", "Space", "WebHome");

    private static final String OPEN = "{~\"query~\":{~\"filters~\":[{~\"property~\":~\"status~\","
        + "~\"constraints~\":[{~\"operator~\":~\"o~\",~\"value~\":~\"~\"}]}]~}~}";

    /**
     * The series of a chart: the open and the closed work packages.
     */
    private static final String SERIES = "[" + OPEN + ",{~\"query~\":{~\"filters~\":[{~\"property~\":~\"status~\","
        + "~\"constraints~\":[{~\"operator~\":~\"c~\",~\"value~\":~\"~\"}]}]~}~}]";

    private static final String PROJECT_FILTER = "{~\"query~\":{~\"filters~\":[{~\"property~\":~\"project~\","
        + "~\"constraints~\":[{~\"operator~\":~\"=~\",~\"value~\":~\"7~\"}]}]~}~}";

    @InjectMockitoOldcore
    private MockitoOldcore oldcore;

    @InjectComponentManager
    private MockitoComponentManager componentManager;

    @MockComponent
    private RelationsManager relationsManager;

    @MockComponent
    private MacroManager macroManager;

    @MockComponent
    private MacroContentParser macroContentParser;

    /**
     * Used by the plain text renderer that the parser uses to generate the ids of the headings.
     */
    @MockComponent
    private LinkLabelGenerator linkLabelGenerator;

    private OpenProjectSpaceCreatingListener listener;

    @BeforeEach
    void setUp() throws Exception
    {
        this.listener = this.componentManager.getInstance(EventListener.class,
            OpenProjectSpaceCreatingListener.class.getName());

        // All the features of the OpenProject integration are installed.
        when(this.macroManager.exists(any(MacroId.class))).thenReturn(true);
        // Only the container macro has wiki content, which the listener looks into.
        when(this.macroManager.getMacro(any())).thenThrow(new MacroLookupException("Not a wiki macro"));
        Macro<?> container = mock(Macro.class);
        MacroDescriptor containerDescriptor = mock(MacroDescriptor.class);
        when(containerDescriptor.getContentDescriptor())
            .thenReturn(new DefaultContentDescriptor("", false, Block.LIST_BLOCK_TYPE));
        when(container.getDescriptor()).thenReturn(containerDescriptor);
        doReturn(container).when(this.macroManager).getMacro(new MacroId("container"));
        Parser parser = this.componentManager.getInstance(Parser.class, Syntax.XWIKI_2_1.toIdString());
        when(this.macroContentParser.parse(anyString(), any(), eq(true), eq(false)))
            .thenAnswer(invocation -> parser.parse(new StringReader(invocation.getArgument(0))));
    }

    private void setRelation(String instance, String project)
    {
        BaseObject object = new BaseObject();
        if (instance != null) {
            object.setLargeStringValue(ProjectManagementRelation.FIELD_CLIENT_PARAMS,
                String.format("{\"instance\":\"%s\"}", instance));
        }
        if (project != null) {
            object.setStringValue(ProjectManagementRelation.FIELD_PROJECT, project);
        }
        when(this.relationsManager.getClientRelation(eq(PAGE), eq("openproject"), any()))
            .thenReturn(new ProjectManagementRelation(object));
    }

    /**
     * Creates the page from the template, with the given content, and sends the event of its creation.
     *
     * @return the content of the page saved by the listener
     */
    private String create(String content) throws Exception
    {
        XWikiContext context = this.oldcore.getXWikiContext();
        XWikiDocument page = new XWikiDocument(PAGE);
        page.setSyntax(Syntax.XWIKI_2_1);
        page.setContent(content);
        page.newXObject(SPACE_MARKER_CLASS, context);
        this.oldcore.getSpyXWiki().saveDocument(page, context);
        XWikiDocument created = this.oldcore.getSpyXWiki().getDocument(PAGE, context);

        this.listener.onEvent(new DocumentCreatedEvent(PAGE), created, context);

        return this.oldcore.getSpyXWiki().getDocument(PAGE, context).getContent();
    }

    @Test
    void macrosShowTheWorkPackagesOfTheProject() throws Exception
    {
        setRelation("op", "7");

        String content = create("{{openproject limit=\"15\"}}\nstatus = open\n{{/openproject}}\n\n"
            + "{{openproject/}}\n\n"
            + "{{container}}\n{{openprojectchart property=\"type\" type=\"pie\" filters=\"" + SERIES + "\"/}}\n"
            + "{{/container}}\n\n"
            + "{{openprojectcalendar firstDay=\"MONDAY\"/}}");

        assertEquals("{{openproject limit=\"15\" instance=\"op\"}}\nproject = 7 AND status = open\n"
            + "{{/openproject}}\n\n"
            + "{{openproject instance=\"op\"}}\nproject = 7\n{{/openproject}}\n\n"
            + "{{container}}\n{{openprojectchart property=\"type\" type=\"pie\" filters=\"" + SERIES
            + "\" instance=\"op\"}}\nproject = 7\n{{/openprojectchart}}\n{{/container}}\n\n"
            + "{{openprojectcalendar firstDay=\"MONDAY\" instance=\"op\"}}\nproject = 7\n{{/openprojectcalendar}}",
            content);
        assertNull(this.oldcore.getSpyXWiki().getDocument(PAGE, this.oldcore.getXWikiContext())
            .getXObject(SPACE_MARKER_CLASS));
    }

    @Test
    void filtersParameterOfAListGetsTheProject() throws Exception
    {
        // A template customized before the queries were written in the macro content: the list can't have both.
        setRelation("op", "7");

        String content = create("{{openproject filters=\"" + OPEN + "\"/}}");

        assertEquals("{{openproject filters=\"{~\"query~\":{~\"filters~\":[{~\"property~\":~\"status~\","
            + "~\"constraints~\":[{~\"operator~\":~\"o~\",~\"value~\":~\"~\"}]},{~\"property~\":~\"project~\","
            + "~\"constraints~\":[{~\"operator~\":~\"=~\",~\"value~\":~\"7~\"}]}]~}~}\" instance=\"op\"/}}",
            content);
    }

    @Test
    void macrosThatAlreadySelectTheirWorkPackagesAreKept() throws Exception
    {
        setRelation("op", "7");

        String filters = "{~\"query~\":{~\"filters~\":[{~\"property~\":~\"project~\","
            + "~\"constraints~\":[{~\"operator~\":~\"=~\",~\"value~\":~\"3~\"}]}]~}~}";
        String content = create("{{openproject}}\nstatus = open AND project IN (3, 4)\n{{/openproject}}\n\n"
            + "{{openproject}}\n\"project\" = 3\n{{/openproject}}\n\n"
            + "{{openproject source=\"list\"}}\nAC-2\n{{/openproject}}\n\n"
            + "{{openproject identifier=\"12\"/}}\n\n"
            + "{{openproject filters=\"" + filters + "\"/}}\n\n"
            + "{{openproject}}\nstatus = (\n{{/openproject}}\n\n"
            + "{{openprojectnews/}}");

        assertEquals("{{openproject instance=\"op\"}}\nstatus = open AND project IN (3, 4)\n{{/openproject}}\n\n"
            + "{{openproject instance=\"op\"}}\n\"project\" = 3\n{{/openproject}}\n\n"
            + "{{openproject source=\"list\" instance=\"op\"}}\nAC-2\n{{/openproject}}\n\n"
            + "{{openproject identifier=\"12\" instance=\"op\"/}}\n\n"
            + "{{openproject filters=\"" + filters + "\" instance=\"op\"/}}\n\n"
            + "{{openproject instance=\"op\"}}\nstatus = (\n{{/openproject}}\n\n"
            + "{{openprojectnews/}}", content);
    }

    @Test
    void emptyFiltersGetTheProject() throws Exception
    {
        setRelation("op", "7");

        String content = create("{{openproject filters=\"[]\"/}}\n\n{{openprojectcalendar filters=\"{~\"query~\":{}~}\"/}}");

        assertEquals("{{openproject filters=\"" + PROJECT_FILTER + "\" instance=\"op\"/}}\n\n"
            + "{{openprojectcalendar filters=\"" + PROJECT_FILTER + "\" instance=\"op\"/}}", content);
    }

    @Test
    void queryMentioningTheProjectInAValueGetsTheProject() throws Exception
    {
        setRelation("op", "7");

        assertEquals("{{openproject instance=\"op\"}}\nproject = 7 AND subject ~ \"Q3 AND project = launch\"\n"
            + "{{/openproject}}", create("{{openproject}}\nsubject ~ \"Q3 AND project = launch\"\n{{/openproject}}"));
    }

    @Test
    void orderedQueryKeepsItsOrder() throws Exception
    {
        setRelation("op", "7");

        assertEquals("{{openproject instance=\"op\"}}\nproject = 7 order by dueDate DESC\n{{/openproject}}\n\n"
            + "{{openproject instance=\"op\"}}\nproject = 7 AND status = open ORDER BY dueDate\n{{/openproject}}",
            create("{{openproject}}\norder by dueDate DESC\n{{/openproject}}\n\n"
                + "{{openproject}}\nstatus = open ORDER BY dueDate\n{{/openproject}}"));
    }

    @Test
    void chartQueryGetsTheProjectBesideItsSeries() throws Exception
    {
        setRelation("op", "7");

        assertEquals("{{openprojectchart filters=\"" + SERIES + "\" instance=\"op\"}}\nproject = 7 AND type = Bug\n"
            + "{{/openprojectchart}}",
            create("{{openprojectchart filters=\"" + SERIES + "\"}}\ntype = Bug\n{{/openprojectchart}}"));
    }

    @Test
    void projectWithoutInstance() throws Exception
    {
        setRelation(null, "7");

        assertEquals("{{openproject}}\nproject = 7\n{{/openproject}}", create("{{openproject/}}"));
    }

    @Test
    void instanceWithoutProject() throws Exception
    {
        setRelation("op", null);

        assertEquals("{{openproject instance=\"op\"/}}", create("{{openproject/}}"));
    }

    @Test
    void macrosOfUninstalledFeaturesAreRemoved() throws Exception
    {
        setRelation("op", "7");
        when(this.macroManager.exists(new MacroId("openprojectcalendar"))).thenReturn(false);
        when(this.macroManager.exists(new MacroId("openprojectchart"))).thenReturn(false);

        // The section holding only the calendar is removed; the chart is removed from the content of the container.
        assertEquals("= Specifications =\n\nText\n\n== Tickets ==\n\n{{openproject instance=\"op\"}}\nproject = 7\n"
            + "{{/openproject}}\n\n{{container}}\nBefore the chart.\n{{/container}}",
            create("= Specifications =\n\nText\n\n== Calendar ==\n\n{{openprojectcalendar firstDay=\"MONDAY\"/}}\n\n"
                + "== Tickets ==\n\n{{openproject/}}\n\n{{container}}\nBefore the chart.\n\n{{openprojectchart/}}\n"
                + "{{/container}}"));
    }

    @Test
    void sectionOfUninstalledChartsIsRemoved() throws Exception
    {
        setRelation("op", "7");
        when(this.macroManager.exists(new MacroId("openprojectchart"))).thenReturn(false);

        // The layout of the charts in the space template: their columns, container and section are removed.
        assertEquals("== Assigned to Me ==\n\n{{openproject instance=\"op\"}}\nproject = 7\n{{/openproject}}\n\n"
            + "== Useful Links ==\n\nLinks",
            create("== Assigned to Me ==\n\n{{openproject/}}\n\n== Project Health Charts ==\n\n"
                + "{{container layoutStyle=\"columns\"}}\n(((\n{{openprojectchart filters=\"" + SERIES + "\"/}}\n)))\n\n"
                + "(((\n{{openprojectchart property=\"type\" type=\"pie\"/}}\n)))\n{{/container}}\n\n"
                + "== Useful Links ==\n\nLinks"));
    }

    @Test
    void customizedLayoutOfUninstalledChartsIsKept() throws Exception
    {
        when(this.macroManager.exists(new MacroId("openprojectchart"))).thenReturn(false);

        // The cell keeps the columns of the table aligned, and the page keeps its parent section.
        assertEquals("= Overview =\n\n|=Chart|=Text\n||Text",
            create("= Overview =\n\n|=Chart|=Text\n|{{openprojectchart/}}|Text\n\n"
                + "== Charts ==\n\n{{openprojectchart/}}"));
    }

    @Test
    void macrosOfUninstalledFeaturesAreRemovedWithoutRelation() throws Exception
    {
        when(this.macroManager.exists(new MacroId("openprojectcalendar"))).thenReturn(false);

        // The section keeps its other content.
        assertEquals("== Plan ==\n\nThe calendar is gone.",
            create("== Plan ==\n\nThe calendar is gone.\n\n{{openprojectcalendar/}}"));
        // The page keeps waiting for its relation.
        assertNotNull(this.oldcore.getSpyXWiki().getDocument(PAGE, this.oldcore.getXWikiContext())
            .getXObject(SPACE_MARKER_CLASS));
    }

    @Test
    void pageWithoutRelationIsLeftUnchanged() throws Exception
    {
        assertEquals("{{openproject/}}", create("{{openproject/}}"));
        // Only the creation of the page saved it.
        verify(this.oldcore.getSpyXWiki()).saveDocument(any(XWikiDocument.class), any(XWikiContext.class));
    }
}
