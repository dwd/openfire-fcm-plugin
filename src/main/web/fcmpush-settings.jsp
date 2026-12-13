<%@ page
    import="org.jivesoftware.openfire.XMPPServer,
        org.igniterealtime.openfire.fcmpush.FcmPushPlugin,
        org.igniterealtime.openfire.fcmpush.FcmPushProperties,
        org.jivesoftware.util.CookieUtils,
        org.jivesoftware.util.ParamUtils,
        org.jivesoftware.util.StringUtils,
        java.util.HashMap"
    errorPage="error.jsp"%>
<%@ page import="java.util.Map" %>

<%@ taglib uri="admin" prefix="admin" %>
<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c"%>
<%@ taglib uri="http://java.sun.com/jsp/jstl/fmt" prefix="fmt"%>

<%
    final boolean save = request.getParameter( "save" ) != null;

    final Cookie csrfCookie = CookieUtils.getCookie( request, "csrf" );
    final String csrfParam = ParamUtils.getParameter( request, "csrf" );

    final String serviceAccountKeyPath = ParamUtils.getParameter( request, "serviceAccountKeyPath" );
    final String projectId = ParamUtils.getParameter( request, "projectId" );
    final boolean serveClientConfig = ParamUtils.getBooleanParameter( request, "serveClientConfig" );
    final String clientSenderId = ParamUtils.getParameter( request, "clientSenderId" );
    final String clientWebApiKey = ParamUtils.getParameter( request, "clientWebApiKey" );

    // Plugin presence is validated here only to fail fast with a clear error if it is not loaded.
    XMPPServer.getInstance().getPluginManager().getPluginByName( "FCM Push Relay" ).orElseThrow();

    final Map<String, String> errors = new HashMap<>();
    if ( save ) {
        // CSRF has to be done manually.
        if ( csrfCookie == null || csrfParam == null || !csrfCookie.getValue().equals( csrfParam ) ) {
            errors.put( "csrf", "CSRF Failure!" );
        }

        if ( projectId == null || projectId.isBlank() ) {
            errors.put( "projectId", "" );
        }
        if ( serviceAccountKeyPath == null || serviceAccountKeyPath.isBlank() ) {
            errors.put( "serviceAccountKeyPath", "" );
        }
        if ( serveClientConfig && ( clientSenderId == null || clientSenderId.isBlank() || clientWebApiKey == null || clientWebApiKey.isBlank() ) ) {
            errors.put( "clientConfig", "" );
        }

        if ( errors.isEmpty() ) {
            FcmPushProperties.setServiceAccountKeyPath( serviceAccountKeyPath );
            FcmPushProperties.setProjectId( projectId );
            FcmPushProperties.setServeClientConfig( serveClientConfig );
            FcmPushProperties.setClientSenderId( clientSenderId );
            FcmPushProperties.setClientWebApiKey( clientWebApiKey );
            response.sendRedirect( "fcmpush-settings.jsp?settingsSaved=true" );
            return;
        }
    }

    final String csrf = StringUtils.randomString( 15 );
    CookieUtils.setCookie( request, response, "csrf", csrf, -1 );

    pageContext.setAttribute( "csrf", csrf );
    pageContext.setAttribute( "errors", errors );
    pageContext.setAttribute( "serviceAccountKeyPath", save ? serviceAccountKeyPath : FcmPushProperties.getServiceAccountKeyPath() );
    pageContext.setAttribute( "projectId", save ? projectId : FcmPushProperties.getProjectId() );
    pageContext.setAttribute( "serveClientConfig", save ? serveClientConfig : FcmPushProperties.isServeClientConfig() );
    pageContext.setAttribute( "clientSenderId", save ? clientSenderId : FcmPushProperties.getClientSenderId() );
    pageContext.setAttribute( "clientWebApiKey", save ? clientWebApiKey : FcmPushProperties.getClientWebApiKey() );
%>

<html>
    <head>
        <title><fmt:message key="plugin.fcmpush.title" /></title>
        <meta name="pageID" content="fcmpush-settings"/>
    </head>
    <body>

    <c:choose>
        <c:when test="${not empty param.settingsSaved and empty errors}">
            <admin:infoBox type="success"><fmt:message key="plugin.fcmpush.saved.success" /></admin:infoBox>
        </c:when>
        <c:otherwise>
            <c:forEach var="err" items="${errors}">
                <admin:infobox type="error">
                    <c:choose>
                        <c:when test="${err.key eq 'projectId'}"><fmt:message key="plugin.fcmpush.error.projectId.missing"/></c:when>
                        <c:when test="${err.key eq 'serviceAccountKeyPath'}"><fmt:message key="plugin.fcmpush.error.serviceAccountKeyPath.missing"/></c:when>
                        <c:when test="${err.key eq 'clientConfig'}"><fmt:message key="plugin.fcmpush.error.clientConfig.missing"/></c:when>
                        <c:otherwise>
                            <c:if test="${not empty err.value}">
                                <c:out value="${err.value}"/>
                            </c:if>
                            (<c:out value="${err.key}"/>)
                        </c:otherwise>
                    </c:choose>
                </admin:infobox>
            </c:forEach>
        </c:otherwise>
    </c:choose>

    <p><fmt:message key="plugin.fcmpush.directions" /></p>

    <form action="fcmpush-settings.jsp?save" method="post">

        <fmt:message key="plugin.fcmpush.options" var="boxtitle"/>
        <admin:contentBox title="${boxtitle}">

            <table cellpadding="3" cellspacing="0" border="0" width="100%">
                <tr>
                    <td width="40%"><fmt:message key="plugin.fcmpush.serviceAccountKeyPath_label" />:&nbsp;*</td>
                    <td width="60%"><input type="text" size="60" name="serviceAccountKeyPath" value="<c:out value="${serviceAccountKeyPath}"/>"></td>
                </tr>
                <tr>
                    <td><fmt:message key="plugin.fcmpush.projectId_label" />:&nbsp;*</td>
                    <td><input type="text" size="60" name="projectId" value="<c:out value="${projectId}"/>"></td>
                </tr>
                <tr>
                    <td colspan="2"><hr/></td>
                </tr>
                <tr>
                    <td><fmt:message key="plugin.fcmpush.serveClientConfig_label" />:</td>
                    <td><input type="checkbox" name="serveClientConfig" ${serveClientConfig ? 'checked' : ''}></td>
                </tr>
                <tr>
                    <td><fmt:message key="plugin.fcmpush.clientSenderId_label" />:</td>
                    <td><input type="text" size="60" name="clientSenderId" value="<c:out value="${clientSenderId}"/>"></td>
                </tr>
                <tr>
                    <td><fmt:message key="plugin.fcmpush.clientWebApiKey_label" />:</td>
                    <td><input type="text" size="60" name="clientWebApiKey" value="<c:out value="${clientWebApiKey}"/>"></td>
                </tr>
                <tr>
                    <td colspan="2" style="padding-top: 10px"><input type="submit" value="<fmt:message key="plugin.fcmpush.button.save" />"/></td>
                </tr>
            </table>

        </admin:contentBox>

        <span class="jive-description">
            * <fmt:message key="plugin.fcmpush.required" />
        </span>

        <input type="hidden" name="csrf" value="${csrf}">

    </form>

</body>
</html>
