from html.parser import HTMLParser


class PageLinks(HTMLParser):
    def __init__(self, text):
        super().__init__()
        self.canonical = []
        self.styles = []
        self.feed(text)

    def handle_starttag(self, tag, attributes):
        attrs = dict(attributes)
        if tag != "link":
            return
        if attrs.get("rel") == "canonical":
            self.canonical.append(attrs.get("href"))
        elif attrs.get("rel") == "stylesheet":
            self.styles.append(attrs.get("href"))
