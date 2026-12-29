package com.lianpayhub.domain.website;

/** Ordered product button; an empty URL disables the button. */
@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
public class ProductAction {
    public String actionId;
    public String label;
    public String url;
    public String type;
    public String channel;
    public ProductAction() {}
    public ProductAction(String label,String url,String type,String channel){this.label=label;this.url=url;this.type=type;this.channel=channel;}
}
